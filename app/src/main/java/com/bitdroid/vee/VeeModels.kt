package com.bitdroid.vee

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/*
 * Vee's "brain": a small open LLM that runs fully on the phone (no account, no internet once
 * downloaded). Both are Apache-2.0 Qwen2.5 models packaged for MediaPipe by litert-community.
 * The download goes through Android's DownloadManager so it resumes, shows a notification and
 * keeps going if you leave the app.
 */
object VeeModels {

    data class Model(
        val id: String,
        val name: String,
        val size: String,
        val blurb: String,
        val file: String,
        val url: String,
        val maxTokens: Int,
        val minBytes: Long,
    )

    val SMART = Model(
        id = "smart", name = "Vee Smart", size = "1.6 GB",
        blurb = "Best answers. Qwen2.5 1.5B.",
        file = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
        url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/" +
            "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task",
        maxTokens = 4096, minBytes = 1_400_000_000L,
    )
    val LITE = Model(
        id = "lite", name = "Vee Lite", size = "550 MB",
        blurb = "Faster, lighter, a bit less clever. Qwen2.5 0.5B.",
        file = "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        url = "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/" +
            "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
        maxTokens = 1280, minBytes = 450_000_000L,
    )
    val ALL = listOf(SMART, LITE)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("vee_brain", Context.MODE_PRIVATE)
    private fun dir(ctx: Context): File = (ctx.getExternalFilesDir("llm") ?: File(ctx.filesDir, "llm")).apply { mkdirs() }
    fun fileOf(ctx: Context, m: Model) = File(dir(ctx), m.file)

    /** The model that's fully downloaded and selected, or null. */
    fun installed(ctx: Context): Model? {
        val id = prefs(ctx).getString("model", null) ?: return null
        val m = ALL.firstOrNull { it.id == id } ?: return null
        val f = fileOf(ctx, m)
        return if (f.exists() && f.length() >= m.minBytes) m else null
    }

    sealed class Progress {
        object None : Progress()
        data class Running(val model: Model, val fraction: Float, val doneMb: Long, val totalMb: Long) : Progress()
        data class Failed(val model: Model, val reason: String) : Progress()
        data class Done(val model: Model) : Progress()
    }

    fun start(ctx: Context, m: Model) {
        val dm = ctx.getSystemService(DownloadManager::class.java)
        prefs(ctx).getLong("dl_id", -1L).takeIf { it >= 0 }?.let { runCatching { dm.remove(it) } }
        fileOf(ctx, m).delete()
        val req = DownloadManager.Request(Uri.parse(m.url))
            .setTitle("Vee's brain")
            .setDescription("${m.name} · ${m.size}")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(ctx, "llm", m.file)
        val id = dm.enqueue(req)
        prefs(ctx).edit().putLong("dl_id", id).putString("dl_model", m.id).apply()
    }

    fun cancel(ctx: Context) {
        val dm = ctx.getSystemService(DownloadManager::class.java)
        prefs(ctx).getLong("dl_id", -1L).takeIf { it >= 0 }?.let { runCatching { dm.remove(it) } }
        prefs(ctx).edit().remove("dl_id").remove("dl_model").apply()
    }

    /** Poll this (about once a second) while the download screen is open. */
    fun progress(ctx: Context): Progress {
        val p = prefs(ctx)
        val id = p.getLong("dl_id", -1L)
        val m = ALL.firstOrNull { it.id == p.getString("dl_model", null) } ?: return Progress.None
        if (id < 0) return Progress.None
        val dm = ctx.getSystemService(DownloadManager::class.java)
        val c = dm.query(DownloadManager.Query().setFilterById(id)) ?: return Progress.None
        c.use {
            if (!it.moveToFirst()) return Progress.None
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val got = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    p.edit().putString("model", m.id).remove("dl_id").remove("dl_model").apply()
                    Progress.Done(m)
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    p.edit().remove("dl_id").remove("dl_model").apply()
                    Progress.Failed(m, "Download failed (code $reason). Check your connection and storage, then try again.")
                }
                else -> Progress.Running(
                    m,
                    if (total > 0) (got.toFloat() / total).coerceIn(0f, 1f) else 0f,
                    got / 1_000_000, (if (total > 0) total else m.minBytes) / 1_000_000,
                )
            }
        }
    }

    fun delete(ctx: Context) {
        ALL.forEach { fileOf(ctx, it).delete() }
        prefs(ctx).edit().remove("model").apply()
    }
}
