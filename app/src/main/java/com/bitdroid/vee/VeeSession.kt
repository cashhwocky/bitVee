package com.bitdroid.vee

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

/*
 * When Vee is summoned, we don't draw in the system session window — we just launch our own
 * AssistantActivity (the animated orb + voice) and close the session. Cleaner and fully themeable.
 */
class VeeSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val i = Intent(context, AssistantActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        context.startActivity(i)
        hide()
    }
}
