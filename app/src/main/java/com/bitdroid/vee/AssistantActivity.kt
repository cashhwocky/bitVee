package com.bitdroid.vee

import android.Manifest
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
 * Anything that isn't a command becomes a web search. Runs in its own task so summoning her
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

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else say("I need the microphone to listen. Turn it on in Settings.") { finishSoon() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true); setTurnScreenOn(true)
        ears = VoiceEngine.Ears(this)
        brain = CommandHandler(this)
        VoiceEngine.warm(this)
        setContent {
            AssistantUI(
                state = state, heard = heard, reply = reply, level = level,
                onDismiss = { close() },
                onTapDots = { VoiceEngine.shutUp(); ears.stop(); retried = false; begin() },
                onSuggestion = { s -> ears.stop(); handle(s) },
            )
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        if (leaving) return
        heard = ""; reply = ""
        state = VeeState.LISTENING
        ears.listen(
            onLevel = { level = it },
            onPartial = { heard = it },
            onFinal = { handle(it) },
            onError = { onHearError(it) },
        )
    }

    private fun handle(text: String) {
        if (leaving) return
        retried = false
        heard = text
        state = VeeState.THINKING
        val r = brain.command(text) ?: brain.search(brain.clean(text))
        say(r.reply) { if (r.closeAfter) finishSoon() else relisten() }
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
        VoiceEngine.speak(this, text) { then() }
    }

    private fun relisten() { lifecycleScope.launch { delay(250); begin() } }

    private fun finishSoon(ms: Long = 900) {
        leaving = true
        lifecycleScope.launch { delay(ms); finish() }
    }

    private fun close() {
        leaving = true
        VoiceEngine.shutUp()
        ears.stop()
        finish()
    }

    override fun onStop() {
        super.onStop()
        // left (home, another app): don't keep the mic open in the background
        if (!isChangingConfigurations) { ears.stop(); if (!leaving) { leaving = true; finish() } }
    }

    override fun onDestroy() { super.onDestroy(); ears.stop() }
}
