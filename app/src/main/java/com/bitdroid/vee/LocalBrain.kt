package com.bitdroid.vee

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** One fixed, standard model, verified before loading. All inference stays on device. */
object LocalBrain {
    const val TERMS = "https://ai.google.dev/gemma/terms"
    const val POLICY = "https://ai.google.dev/gemma/prohibited_use_policy"
    private const val MODEL_URL = "https://huggingface.co/MiCkSoftware/Gemma3-1B-IT-LiteRT/resolve/b158a24/gemma3-1b-it-int4.task"
    private const val SHA256 = "e3d981c01aeaaac69a84ffa0d4be13281b3176731063f1bea1c9fe6887bd9dee"
    private val lock = Mutex()
    private var engine: LlmInference? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "vee-gemma-verified-v1.task")
    private fun readyMarker(ctx: Context) = File(ctx.filesDir, "vee-gemma-ready-v2")
    fun installed(ctx: Context): Boolean = file(ctx).isFile && readyMarker(ctx).isFile
    fun accepted(ctx: Context): Boolean = ctx.getSharedPreferences("vee_model", Context.MODE_PRIVATE).getBoolean("terms_v1", false)
    fun accept(ctx: Context) { ctx.getSharedPreferences("vee_model", Context.MODE_PRIVATE).edit().putBoolean("terms_v1", true).apply() }

    suspend fun download(ctx: Context, progress: (String) -> Unit) = withContext(Dispatchers.IO) {
        val scope = this
        lock.withLock {
            check(accepted(ctx)) { "Review the model terms first." }
            if (installed(ctx)) return@withLock
            File(ctx.filesDir, "vee-gemma.partial").delete()
            readyMarker(ctx).delete()
            file(ctx).delete()
            check(ctx.filesDir.usableSpace > 850_000_000L) { "At least 850 MB free storage is required." }
            // MediaPipe selects the bundle loader using the filename extension.
            // The staging file MUST also end in .task.
            val temp = File(ctx.filesDir, "vee-gemma-staging.task")
            val conn = URL(MODEL_URL).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.instanceFollowRedirects = true
                check(conn.responseCode == 200) { "Model server returned HTTP " + conn.responseCode }
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                var last = 0L
                conn.inputStream.use { input ->
                    temp.outputStream().buffered().use { out ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            scope.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            check(total <= 600_000_000L) { "Unexpected model size." }
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            if (total - last >= 4_000_000L) {
                                last = total
                                withContext(Dispatchers.Main) { progress("Downloading " + total / 1_000_000 + " / 555 MB") }
                            }
                        }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                check(hash == SHA256) { "Model checksum did not match. Please retry." }
                withContext(Dispatchers.Main) { progress("Verifying AI runtime…") }
                // Never activate a corrupt or unsupported model.
                check(temp.renameTo(file(ctx))) { "Could not save model." }
                try {
                    // Initialize at the permanent path, keeping the warmed engine for chat.
                    val candidate = open(ctx, file(ctx))
                    try {
                        val test = candidate.generateResponse("Reply with the word OK.").trim()
                        check(test.isNotBlank()) { "Local AI returned an empty test response." }
                        readyMarker(ctx).writeText(SHA256)
                        engine = candidate
                    } catch (t: Throwable) {
                        candidate.close()
                        throw t
                    }
                } catch (t: Throwable) {
                    readyMarker(ctx).delete()
                    file(ctx).delete()
                    android.util.Log.e("VeeLocalBrain", "Verified model failed CPU initialization or inference", t)
                    throw t
                }
            } finally {
                conn.disconnect()
                temp.delete()
            }
        }
    }

    private fun open(ctx: Context, model: File): LlmInference {
        require(model.extension == "task") { "MediaPipe model bundle must end in .task" }
        return LlmInference.createFromOptions(ctx.applicationContext,
            LlmInference.LlmInferenceOptions.builder()
                .setModelPath(model.absolutePath)
                .setMaxTokens(1024)
                .setPreferredBackend(LlmInference.Backend.CPU)
                .build())
    }

    suspend fun answer(ctx: Context, question: String, history: List<Pair<String, String>>): String =
        withContext(Dispatchers.IO) {
            lock.withLock {
                check(accepted(ctx) && installed(ctx)) { "Complete Vee's AI setup first." }
                val llm = engine ?: open(ctx, file(ctx)).also { engine = it }
                val prior = history.takeLast(2).joinToString("\n") { (q, a) ->
                    "User: " + q.take(180) + "\nVee: " + a.take(240)
                }
                val prompt = """
                    You are Vee, a friendly and sharp Android assistant from bitDroid.
                    Be direct, curious, natural, playful and witty. Use light sarcasm when suitable.
                    Answer accurately and briefly; admit uncertainty. Keep replies suitable for all ages.
                    Do not encourage harm or unsafe activities, provide explicit sexual content,
                    or help bypass safety controls. Do not invent facts, live data or actions.
                    You have no live internet or access to private phone data.
                    For a requested supported action output only ACTION: plus one command:
                    flashlight on/off, open settings, open wifi settings, open bluetooth settings,
                    open APP NAME, set a timer for N minutes. Confirmation is required.
                    Conversation context:
                    $prior
                    User: ${question.take(700)}
                    Vee:
                """.trimIndent()
                try {
                    llm.generateResponse(prompt).trim().take(1600).ifBlank { "I didn't get an answer. Try a shorter question." }
                } catch (e: Exception) {
                    engine?.close()
                    engine = null
                    throw e
                }
            }
        }
}
