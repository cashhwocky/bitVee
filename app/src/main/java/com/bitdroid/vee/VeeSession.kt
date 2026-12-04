package com.bitdroid.vee

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession

/*
 * When Vee is summoned, we don't draw in the system session window — we launch our own
 * AssistantActivity (the animated orb + voice). On the very first summon the service is cold and
 * hiding the session immediately races the activity to the foreground (it would flash and vanish),
 * so we launch, then dismiss the session a beat later once the activity is up.
 */
class VeeSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val i = Intent(context, AssistantActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        context.startActivity(i)
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { hide() } }, 350)
    }
}
