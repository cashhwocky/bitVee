package com.bitdroid.vee

import android.speech.RecognitionService

/*
 * Declared so Vee can be selected as the assistant's recognition provider. Vee itself uses the
 * system SpeechRecognizer for input, so this is a thin stub to satisfy the role requirement.
 */
class VeeRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: android.content.Intent?, listener: Callback?) {
        listener?.error(android.speech.SpeechRecognizer.ERROR_CLIENT)
    }
    override fun onCancel(listener: Callback?) {}
    override fun onStopListening(listener: Callback?) {}
}
