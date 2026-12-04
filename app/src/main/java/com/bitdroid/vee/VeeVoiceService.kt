package com.bitdroid.vee

import android.service.voice.VoiceInteractionService

/*
 * The always-registered half of the assistant role. Android keeps this running while Vee is the
 * "Digital assistant app", so it's the perfect place to load her voice ahead of time: by the time
 * you hold the power button she can answer straight away.
 */
class VeeVoiceService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        VoiceEngine.warm(this)
    }
}
