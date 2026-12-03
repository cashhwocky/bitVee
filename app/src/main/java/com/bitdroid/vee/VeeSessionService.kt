package com.bitdroid.vee

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Spawns a Vee session each time the assistant is summoned (power-hold, "assist" gesture). */
class VeeSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = VeeSession(this)
}
