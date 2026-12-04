package com.bitdroid.vee

import android.Manifest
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

/*
 * The face of Vee. Launches on power-hold (assist) or from the icon. Flow:
 *   warm up voice -> listen -> show what you said -> run the command -> speak the reply -> close.
 */
class AssistantActivity : ComponentActivity() {

    private lateinit var voice: VoiceEngine
    private lateinit var brain: CommandHandler

    private var state by mutableStateOf(VeeState.IDLE)
    private var heard by mutableStateOf("")
    private var reply by mutableStateOf("")
    private var amplitude by mutableStateOf(0f)
    private var retried = false

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else {
            reply = "I need the microphone to listen. Enable it in settings."
            state = VeeState.SPEAKING
            voice.speak(lifecycleScope, reply) { finishSoon() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true); setTurnScreenOn(true)
        voice = VoiceEngine(this)
        brain = CommandHandler(this)
        setContent { AssistantUI(state, heard, reply, amplitude) }
        voice.initTts(lifecycleScope)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun begin() {
        state = VeeState.LISTENING
        voice.listen(
            onPartial = { heard = it },
            onFinal = { text ->
                retried = false
                heard = text
                state = VeeState.THINKING
                lifecycleScope.launchWhenResumed {
                    delay(250)
                    val res = brain.handle(text)
                    reply = res.reply
                    state = VeeState.SPEAKING
                    voice.speak(lifecycleScope, res.reply) { if (res.closeAfter) finishSoon() else relisten() }
                }
            },
            onError = { code ->
                val softMiss = code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                if (softMiss && !retried) {
                    // first miss: nudge once and listen again instead of quitting
                    retried = true
                    reply = "I'm listening…"
                    state = VeeState.SPEAKING
                    voice.speak(lifecycleScope, "I'm listening") { relisten() }
                } else {
                    reply = if (softMiss) "Didn't catch that — hold power to try again." else "Something went wrong hearing you."
                    state = VeeState.SPEAKING
                    voice.speak(lifecycleScope, reply) { finishSoon() }
                }
            },
        )
    }

    private fun relisten() { lifecycleScope.launchWhenResumed { delay(300); begin() } }
    private fun finishSoon() { lifecycleScope.launchWhenResumed { delay(1200); finish() } }

    override fun onDestroy() { super.onDestroy(); voice.release() }
}
