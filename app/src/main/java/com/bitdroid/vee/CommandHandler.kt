package com.bitdroid.vee

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings

/*
 * Vee's Phase-1 brain: no AI model, just reliable device commands. Takes what you said and does
 * it, returning a short line for her to speak back. Everything here is free and offline
 * (except a web search, which opens the browser).
 */
class CommandHandler(private val ctx: Context) {

    data class Result(val reply: String, val closeAfter: Boolean = true)

    fun handle(raw: String): Result {
        val t = raw.lowercase().trim()
        if (t.isBlank()) return Result("I didn't catch that. Try again?", closeAfter = false)

        // greetings / identity
        if (t.matches(Regex("(hi|hey|hello|yo|sup)\\b.*"))) return Result("Hey! What can I do?", closeAfter = false)
        if ("your name" in t || "who are you" in t) return Result("I'm Vee, your bitDroid assistant.", closeAfter = false)
        if ("thank" in t) return Result("Anytime!")

        // flashlight / torch
        if ("flashlight" in t || "torch" in t) {
            val on = !("off" in t || "turn off" in t)
            return if (setTorch(on)) Result(if (on) "Flashlight on." else "Flashlight off.")
                   else Result("I couldn't reach the flashlight.")
        }

        // timer: "set a timer for 10 minutes"
        Regex("timer.*?(\\d+)\\s*(second|minute|hour)").find(t)?.let { m ->
            val n = m.groupValues[1].toInt()
            val secs = when (m.groupValues[2]) { "second" -> n; "hour" -> n * 3600; else -> n * 60 }
            val i = Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, secs).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return if (start(i)) Result("Timer set for ${m.groupValues[1]} ${m.groupValues[2]}s.")
                   else Result("I couldn't set a timer.")
        }

        // alarm: "set an alarm for 7 30" / "7 am"
        if ("alarm" in t) {
            val m = Regex("(\\d{1,2})[:\\s]?(\\d{2})?\\s*(am|pm)?").find(t)
            val i = Intent(AlarmClock.ACTION_SET_ALARM).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (m != null) {
                var hr = m.groupValues[1].toIntOrNull() ?: 7
                val min = m.groupValues[2].toIntOrNull() ?: 0
                if (m.groupValues[3] == "pm" && hr < 12) hr += 12
                if (m.groupValues[3] == "am" && hr == 12) hr = 0
                i.putExtra(AlarmClock.EXTRA_HOUR, hr).putExtra(AlarmClock.EXTRA_MINUTES, min)
            }
            return if (start(i)) Result("Setting your alarm.") else Result("I couldn't open alarms.")
        }

        // weather -> bitPrecip, else a web search
        if ("weather" in t || "forecast" in t) {
            val precip = ctx.packageManager.getLaunchIntentForPackage("com.bitdroid.precip")
            return if (precip != null && start(precip.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                Result("Here's the weather.") else webSearch("weather")
        }

        // call: "call mom" -> dialer (no call permission needed)
        Regex("(call|dial)\\s+(.+)").find(t)?.let { m ->
            val who = m.groupValues[2]
            val num = who.filter { it.isDigit() || it == '+' }
            val i = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (num.length >= 3) i.data = Uri.parse("tel:$num")
            return if (start(i)) Result("Opening the dialer for $who.") else Result("I couldn't open the dialer.")
        }

        // settings panels
        if ("wifi" in t || "wi-fi" in t) return panel(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi settings.")
        if ("bluetooth" in t) return panel(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth settings.")
        if ("settings" in t && "open" in t) return panel(Settings.ACTION_SETTINGS, "Settings.")

        // open an app by name: "open <app>"
        Regex("open\\s+(.+)").find(t)?.let { m ->
            val name = m.groupValues[1].removeSuffix(" app").trim()
            val launch = appByName(name)
            return if (launch != null && start(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)))
                Result("Opening $name.") else webSearch(name)
        }

        // "search X" / "google X"
        Regex("(search|google|look up)\\s+(?:for\\s+)?(.+)").find(t)?.let { return webSearch(it.groupValues[2]) }

        // fallback: web search the whole phrase
        return webSearch(raw)
    }

    private fun appByName(name: String): Intent? {
        val pm = ctx.packageManager
        val target = name.lowercase().replace(" ", "")
        val apps = pm.getInstalledApplications(0)
        var best: String? = null
        for (a in apps) {
            val label = pm.getApplicationLabel(a).toString().lowercase().replace(" ", "")
            if (label == target) { best = a.packageName; break }
            if (best == null && (label.contains(target) || target.contains(label)) && label.isNotEmpty()) best = a.packageName
        }
        return best?.let { pm.getLaunchIntentForPackage(it) }
    }

    private fun setTorch(on: Boolean): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = cm.cameraIdList.firstOrNull { cid ->
            cm.getCameraCharacteristics(cid)
                .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return false
        cm.setTorchMode(id, on); true
    }.getOrDefault(false)

    private fun webSearch(q: String): Result {
        val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!start(i)) start(Intent(Intent.ACTION_VIEW,
            Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return Result("Here's what I found for $q.")
    }

    private fun panel(action: String, reply: String): Result =
        if (start(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) Result(reply) else Result("I couldn't open that.")

    private fun start(i: Intent): Boolean = runCatching { ctx.startActivity(i); true }.getOrDefault(false)
}
