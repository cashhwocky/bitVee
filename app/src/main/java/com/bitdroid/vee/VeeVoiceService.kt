package com.bitdroid.vee

import android.service.voice.VoiceInteractionService

/*
 * The always-registered half of the assistant role. Android keeps this alive so Vee can be the
 * "Digital assistant app"; the actual UI work happens in VeeSessionService -> VeeSession.
 */
class VeeVoiceService : VoiceInteractionService()
