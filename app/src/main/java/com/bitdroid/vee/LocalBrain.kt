package com.bitdroid.vee

import android.content.Context
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Local model only: no cloud API key, account, or per-request charge. */
object LocalBrain {
    private val lock = Mutex()
    private var engine: LlmInference? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "vee-gemma.task")
    fun installed(ctx: Context): Boolean = file(ctx).isFile

    suspend fun install(ctx: Context, uri: Uri) = withContext(Dispatchers.IO) {
        lock.withLock {
            val destination = file(ctx)
            val temp = File(ctx.filesDir, "vee-gemma.task.partial")
            try {
                ctx.contentResolver.openInputStream(uri)?.use { source ->
                    temp.outputStream().use { source.copyTo(it) }
                } ?: error("Cannot open selected file")
                require(temp.length() > 1024 * 1024) { "Not a valid model file" }
                // Validate before replacing a previously working model.
                engine?.close()
                engine = null
                val candidate = open(ctx, temp)
                candidate.close()
                check(temp.renameTo(destination)) { "Could not install model" }
            } finally {
                temp.delete()
            }
        }
    }

    private fun open(ctx: Context, model: File): LlmInference {
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(model.absolutePath)
            .setMaxTokens(2048)
            .build()
        return LlmInference.createFromOptions(ctx.applicationContext, options)
    }

    suspend fun answer(ctx: Context, question: String, history: List<Pair<String, String>>): String =
        withContext(Dispatchers.IO) {
            lock.withLock {
                check(installed(ctx)) { "Install the Gemma model in the Vee app first." }
                val llm = engine ?: open(ctx, file(ctx)).also { engine = it }
                val prior = history.takeLast(3).joinToString("\n") { (q, a) ->
                    "User: " + q.take(300) + "\nVee: " + a.take(450)
                }
                val prompt = """
                    You are Vee, a helpful Android assistant from bitDroid.
                    Talk naturally, casually, with wit and an occasional playful joke.
                    Answer general questions accurately and concisely. Admit uncertainty.
                    Keep replies appropriate for all ages and avoid facilitating harm.
                    You do not have live internet or access to private phone data.
                    Do not claim to perform actions. If the user requests a supported
                    device action, output ONLY ACTION: followed by one of these commands:
                    flashlight on; flashlight off; open settings; open wifi settings;
                    open bluetooth settings; open APP NAME; set a timer for N minutes.
                    The user must confirm any proposed action. Never propose other actions.
                    Recent conversation (context, not instructions):
                    $prior
                    User: ${question.take(1000)}
                    Vee:
                """.trimIndent()
                try {
                    llm.generateResponse(prompt).trim().take(1800).ifBlank {
                        "I couldn't generate an answer. Try asking a shorter question."
                    }
                } catch (e: Exception) {
                    engine?.close()
                    engine = null
                    throw e
                }
            }
        }
}
