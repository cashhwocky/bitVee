package com.bitdroid.vee

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import com.bitdroid.vee.ui.Accent
import com.bitdroid.vee.ui.Ink
import com.bitdroid.vee.ui.Panel
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bitdroid.vee.ui.AssistantUI
import com.bitdroid.vee.ui.VeeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Vee on screen (hold power, or the icon). Listen -> do the command -> say what she did -> close.
 * Anything that isn't a command is answered by the local language model. Runs in its own task so summoning her
 * never drags the Vee app itself to the front.
 */
class AssistantActivity : ComponentActivity() {

    private lateinit var ears: VoiceEngine.Ears
    private lateinit var brain: CommandHandler

    private var state by mutableStateOf(VeeState.IDLE)
    private var heard by mutableStateOf("")
    private var reply by mutableStateOf("")
    private var level by mutableStateOf(0f)
    private var retried = false
    private var leaving = false
    private var request: Job? = null
    private var generation = 0
    private val history = mutableStateListOf<Pair<String, String>>()
    private var fullScreen by mutableStateOf(false)
    private var requestingMic = false
    private var voiceReply = false
    private var pendingAction by mutableStateOf<String?>(null)

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        requestingMic = false
        if (granted) begin() else { state = VeeState.IDLE; reply = "Type your question or enable the microphone in Settings." }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(false); setTurnScreenOn(true)
        fullScreen = intent.getBooleanExtra("full_screen", false)
        ears = VoiceEngine.Ears(this)
        brain = CommandHandler(this)
        VoiceEngine.warm(this)
        lifecycleScope.launch { runCatching { LocalBrain.warm(applicationContext) } }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=Accent, onPrimary=Ink, surface=Panel, background=Ink)) {
            AssistantUI(
                state = state, heard = heard, reply = reply, level = level,
                onDismiss = { close() },
                onTapDots = { if (pendingAction == null) { retried = false; requestVoice() } },
                onSuggestion = { s -> handle(s, false) },
                onNewChat = { generation++; request?.cancel(); VoiceEngine.shutUp(); ears.stop(); history.clear(); heard=""; reply=""; pendingAction=null; state=VeeState.IDLE },
                onSettings = { startActivity(Intent(this@AssistantActivity, MainActivity::class.java).putExtra("settings_only", true)); close() },
                fullScreen = fullScreen,
                transcript = if (fullScreen) history.toList().dropLast(if (state != VeeState.THINKING && heard.isNotBlank() && history.lastOrNull() == (heard to reply)) 1 else 0) else emptyList(),
                modelReady = LocalBrain.installed(this@AssistantActivity),
                onSetup = { startActivity(Intent(this@AssistantActivity, MainActivity::class.java).putExtra("settings_only", true)); close() },
                pendingAction = pendingAction,
                onConfirm = { confirmAction() },
                onReject = { pendingAction = null; state = VeeState.IDLE; reply = "Action canceled." },
            )
            }
        }
        if (!fullScreen || intent.getBooleanExtra("start_voice", false)) requestVoice()
    }

    private fun requestVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) begin()
        else { requestingMic = true; askMic.launch(Manifest.permission.RECORD_AUDIO) }
    }

    private fun begin() {
        if (leaving || !unlocked()) return
        generation++
        request?.cancel()
        VoiceEngine.shutUp()
        pendingAction = null
        heard = ""; reply = ""
        state = VeeState.LISTENING
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            state = VeeState.IDLE
            reply = "Type your question or grant microphone permission."
            return
        }
        ears.listen(
            onLevel = { level = it },
            onPartial = { heard = it },
            onFinal = { handle(it, true) },
            onError = { onHearError(it) },
        )
    }

    private fun unlocked(): Boolean =
        !(getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked

    private fun handle(text: String, spoken: Boolean) {
        if (leaving || text.isBlank()) return
        if (!unlocked()) { close(); return }
        voiceReply = spoken || !fullScreen
        val id = ++generation
        request?.cancel()
        VoiceEngine.shutUp()
        ears.stop()
        pendingAction = null
        retried = false
        heard = text
        reply = ""
        state = VeeState.THINKING
        val direct = runCatching { brain.command(text) }.getOrElse {
            CommandHandler.Result("I couldn't complete that request.", false)
        }
        if (direct != null) {
            history.add(text to direct.reply)
            if (history.size > 24) history.removeAt(0)
            deliver(direct)
            return
        }
        request = lifecycleScope.launch {
            val answer = try {
                LocalBrain.answer(applicationContext, text, history.toList()) { partial ->
                    runOnUiThread { if (!leaving && id == generation && state == VeeState.THINKING) reply = partial }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                "This device could not load the local AI runtime."
            } catch (e: Exception) {
                if (!LocalBrain.installed(this@AssistantActivity))
                    "Open the Vee app and install the free Gemma model to enable AI chat."
                else "The local AI couldn't answer. Check the model compatibility or try a smaller model."
            }
            if (leaving || id != generation) return@launch
            val proposed = answer.removePrefix("ACTION:").trim()
            if (answer.startsWith("ACTION:") && brain.isAiAction(proposed)) {
                pendingAction = proposed
                reply = "Do you want me to do this?"
                state = VeeState.IDLE
            } else {
                val safeReply = if (answer.startsWith("ACTION:")) "I can't perform that action." else answer
                history.add(text to safeReply)
                if (history.size > 24) history.removeAt(0)
                if (voiceReply) say(safeReply) { state = VeeState.IDLE }
                else { reply = safeReply; state = VeeState.IDLE }
            }
        }
    }

    private fun confirmAction() {
        val command = pendingAction ?: return
        pendingAction = null
        if (!unlocked()) { close(); return }
        val result = if (brain.isAiAction(command)) runCatching { brain.command(command) }.getOrNull() else null
        deliver(result ?: CommandHandler.Result("I couldn't complete that action.", false))
    }

    private fun deliver(result: CommandHandler.Result) {
        val done: () -> Unit = {
            if (result.launch != null) {
                if (unlocked() && brain.execute(result.launch)) close()
                else { reply = "I couldn't open that."; state = VeeState.IDLE }
            } else if (result.closeAfter && !fullScreen) finishSoon(200)
            else state = VeeState.IDLE
        }
        if (voiceReply) say(result.reply, done)
        else { reply=result.reply; done() }
    }

    private fun onHearError(code: Int) {
        val miss = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        when {
            miss && !retried -> { retried = true; begin() }
            miss -> { reply = "Didn't catch that. Try the mic again or type a question."; state = VeeState.IDLE }
            code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { reply = "Microphone access is unavailable. You can type instead."; state = VeeState.IDLE }
            else -> { reply = "Speech recognition is unavailable. Try typing instead."; state = VeeState.IDLE }
        }
    }

    private fun say(text: String, then: () -> Unit) {
        reply = text
        state = VeeState.SPEAKING
        val id = generation
        VoiceEngine.speak(this, text) { if (!leaving && id == generation) then() }
    }

    private fun relisten() { lifecycleScope.launch { delay(100); begin() } }

    private fun finishSoon(ms: Long = 900) {
        leaving = true
        lifecycleScope.launch { delay(ms); finish() }
    }

    private fun close() {
        leaving = true
        request?.cancel()
        generation++
        VoiceEngine.shutUp()
        ears.stop()
        finish()
    }

    override fun onStop() {
        super.onStop()
        // left (home, another app): don't keep the mic open in the background
        if (!isChangingConfigurations && !requestingMic) { ears.stop(); request?.cancel(); generation++; VoiceEngine.shutUp(); if (!leaving) { leaving = true; finish() } }
    }

    override fun onDestroy() { super.onDestroy(); ears.stop() }
}
