package com.bitdroid.vee

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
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
    private val history = mutableListOf<Pair<String, String>>()
    private var pendingAction by mutableStateOf<String?>(null)

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else { state = VeeState.IDLE; reply = "Type your question or enable the microphone in Settings." }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(false); setTurnScreenOn(true)
        ears = VoiceEngine.Ears(this)
        brain = CommandHandler(this)
        VoiceEngine.warm(this)
        setContent {
            AssistantUI(
                state = state, heard = heard, reply = reply, level = level,
                onDismiss = { close() },
                onTapDots = { if (pendingAction == null) { retried = false; begin() } },
                onSuggestion = { s -> handle(s) },
                pendingAction = pendingAction,
                onConfirm = { confirmAction() },
                onReject = { pendingAction = null; state = VeeState.IDLE; reply = "Action canceled." },
            )
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        if (leaving) return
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
            onFinal = { handle(it) },
            onError = { onHearError(it) },
        )
    }

    private fun unlocked(): Boolean =
        !(getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isDeviceLocked

    private fun handle(text: String) {
        if (leaving || text.isBlank()) return
        if (!unlocked()) { close(); return }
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
            say(direct.reply) { if (direct.closeAfter) finishSoon() else state = VeeState.IDLE }
            return
        }
        request = lifecycleScope.launch {
            val answer = try {
                LocalBrain.answer(applicationContext, text, history.toList())
            } catch (e: CancellationException) {
                throw e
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
                if (history.size > 3) history.removeAt(0)
                say(safeReply) { state = VeeState.IDLE }
            }
        }
    }

    private fun confirmAction() {
        val command = pendingAction ?: return
        pendingAction = null
        if (!unlocked()) { close(); return }
        val result = if (brain.isAiAction(command)) runCatching { brain.command(command) }.getOrNull() else null
        say(result?.reply ?: "I couldn't complete that action.") { state = VeeState.IDLE }
    }

    private fun onHearError(code: Int) {
        val miss = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        when {
            miss && !retried -> { retried = true; say("I'm listening") { relisten() } }
            miss -> say("Didn't catch that. Hold power to try again.") { finishSoon() }
            code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> say("I need the microphone. Turn it on in Settings.") { finishSoon() }
            else -> say("Something went wrong hearing you.") { finishSoon() }
        }
    }

    private fun say(text: String, then: () -> Unit) {
        reply = text
        state = VeeState.SPEAKING
        val id = generation
        VoiceEngine.speak(this, text) { if (!leaving && id == generation) then() }
    }

    private fun relisten() { lifecycleScope.launch { delay(250); begin() } }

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
        if (!isChangingConfigurations) { ears.stop(); request?.cancel(); generation++; VoiceEngine.shutUp(); if (!leaving) { leaving = true; finish() } }
    }

    override fun onDestroy() { super.onDestroy(); ears.stop() }
}
