package com.bitdroid.vee

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bitdroid.vee.ui.AssistantUI
import com.bitdroid.vee.ui.VeeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * The face of Vee. Launches on power-hold (assist) or from the icon. Flow:
 *   listen -> quick command? do it : ask the on-device LLM -> speak the answer -> listen for a
 *   follow-up (quietly closes if you don't say anything).
 */
class AssistantActivity : ComponentActivity() {

    private lateinit var voice: VoiceEngine
    private lateinit var brain: CommandHandler

    private var state by mutableStateOf(VeeState.IDLE)
    private var heard by mutableStateOf("")
    private var reply by mutableStateOf("")
    private var amplitude by mutableStateOf(0f)
    private var retried = false
    private var followUp = false
    private var leaving = false

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else {
            say("I need the microphone to listen. Turn it on in Settings.") { finishSoon() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true); setTurnScreenOn(true)
        voice = VoiceEngine(this)
        brain = CommandHandler(this)
        setContent {
            AssistantUI(
                state = state, heard = heard, reply = reply, amplitude = amplitude,
                hasBrain = LlmBrain.available(this),
                onTap = { if (state == VeeState.IDLE || state == VeeState.SPEAKING) { voice.stopListening(); begin() } },
                onType = { openChat() },
            )
        }
        voice.initTts(lifecycleScope)
        if (LlmBrain.available(this)) LlmBrain.preload(this)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        if (leaving) return
        state = VeeState.LISTENING
        voice.listen(
            onPartial = { heard = it },
            onFinal = { text -> handle(text) },
            onError = { code -> onHearError(code) },
        )
    }

    private fun handle(text: String) {
        retried = false
        followUp = false
        heard = text
        reply = ""
        state = VeeState.THINKING
        val cmd = brain.command(text)
        if (cmd != null) {
            say(cmd.reply) { if (cmd.closeAfter) finishSoon() else relisten(false) }
            return
        }
        if (!LlmBrain.available(this)) {
            // no brain yet: search the web for it like before
            val r = brain.search(brain.clean(text))
            say(r.reply) { finishSoon() }
            return
        }
        LlmBrain.ask(
            this, text, spoken = true,
            onPartial = { reply = it },
            onDone = { answer ->
                reply = answer
                say(LlmBrain.forSpeech(answer), show = false) { relisten(true) }
            },
            onError = { msg -> say(msg) { finishSoon() } },
        )
    }

    private fun onHearError(code: Int) {
        val softMiss = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        when {
            // after an answer, silence just means "I'm done" -> close quietly
            softMiss && followUp -> finishSoon(400)
            softMiss && !retried -> { retried = true; say("I'm listening") { relisten(false) } }
            softMiss -> say("Didn't catch that. Hold power to try again.") { finishSoon() }
            else -> say("Something went wrong hearing you.") { finishSoon() }
        }
    }

    private fun say(text: String, show: Boolean = true, then: () -> Unit) {
        if (show) reply = text
        state = VeeState.SPEAKING
        voice.speak(lifecycleScope, text) { then() }
    }

    private fun relisten(asFollowUp: Boolean) {
        lifecycleScope.launch { delay(300); followUp = asFollowUp; begin() }
    }

    private fun openChat() {
        leaving = true
        voice.stopListening()
        startActivity(Intent(this, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun finishSoon(ms: Long = 1200) {
        leaving = true
        lifecycleScope.launch { delay(ms); finish() }
    }

    override fun onDestroy() { super.onDestroy(); voice.release() }
}
