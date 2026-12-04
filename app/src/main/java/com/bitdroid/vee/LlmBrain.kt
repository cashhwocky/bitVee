package com.bitdroid.vee

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.LlmInferenceSessionOptions
import com.google.mediapipe.tasks.genai.llminference.ProgressListener
import java.util.concurrent.Executors

/*
 * Vee's on-device LLM (MediaPipe LLM Inference + a downloaded Qwen2.5 .task model).
 * One shared engine for the voice assistant and the chat screen. A session keeps the
 * conversation going between turns; it's reset after a while so it never overflows.
 */
object LlmBrain {

    private const val PERSONA =
        "You are Vee, the assistant built into bitDroid, a custom Android OS. " +
        "You're upbeat, warm and a little playful, like a cute anime sidekick, " +
        "but your answers are real and accurate. Keep answers short and clear. " +
        "If you're not sure about something, say so instead of making it up. " +
        "Never use emojis."

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var llm: LlmInference? = null
    private var session: LlmInferenceSession? = null
    private var loadedFile: String? = null
    private var turns = 0
    @Volatile var busy = false; private set

    fun available(ctx: Context) = VeeModels.installed(ctx) != null

    /** Loads the model if needed. Call off the main thread (it takes a few seconds the first time). */
    @Synchronized
    private fun load(ctx: Context): Boolean {
        val m = VeeModels.installed(ctx) ?: return false
        val path = VeeModels.fileOf(ctx, m).absolutePath
        if (llm != null && loadedFile == path) return true
        close()
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(path)
            .setMaxTokens(m.maxTokens)
            .build()
        llm = LlmInference.createFromOptions(ctx.applicationContext, opts)
        loadedFile = path
        newSession()
        return true
    }

    private fun newSession() {
        runCatching { session?.close() }
        val engine = llm ?: return
        session = LlmInferenceSession.createFromOptions(
            engine,
            LlmInferenceSessionOptions.builder()
                .setTopK(40)
                .setTopP(0.95f)
                .setTemperature(0.7f)
                .build(),
        )
        turns = 0
    }

    /** Start a fresh conversation (the chat screen's "New chat"). */
    fun reset() { worker.execute { synchronized(this) { if (llm != null) runCatching { newSession() } } } }

    /** Warm the model up in the background so the first answer is quicker. */
    fun preload(ctx: Context) { worker.execute { runCatching { load(ctx) } } }

    /**
     * Ask Vee something. [onPartial] gets the whole answer so far (on the main thread),
     * [onDone] the finished answer, [onError] a friendly message.
     */
    fun ask(
        ctx: Context,
        text: String,
        spoken: Boolean,
        onPartial: (String) -> Unit,
        onDone: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        busy = true
        worker.execute {
            try {
                if (!load(ctx)) {
                    busy = false
                    main.post { onError("My brain isn't downloaded yet. Open the Vee app to get it.") }
                    return@execute
                }
                // long chats: start over before the context fills up
                if (turns >= (if (VeeModels.installed(ctx)?.id == "lite") 4 else 10)) newSession()
                val prompt = buildString {
                    if (turns == 0) append(PERSONA).append("\n\n")
                    if (spoken) append("(Reply in one or two short sentences; it will be read aloud.)\n")
                    append(text.trim())
                }
                val s = session ?: error("no session")
                val sb = StringBuilder()
                s.addQueryChunk(prompt)
                s.generateResponseAsync(ProgressListener<String> { partial, done ->
                    if (partial != null) sb.append(partial)
                    val now = sb.toString()
                    if (done) {
                        turns++
                        busy = false
                        main.post { onDone(now.trim()) }
                    } else {
                        main.post { onPartial(now) }
                    }
                })
            } catch (t: Throwable) {
                t.printStackTrace()
                busy = false
                synchronized(this) { runCatching { newSession() } }
                main.post { onError("My brain hiccuped. Try asking again.") }
            }
        }
    }

    @Synchronized
    fun close() {
        runCatching { session?.close() }; session = null
        runCatching { llm?.close() }; llm = null
        loadedFile = null
        turns = 0
    }

    /** Text that sounds right when spoken: no markdown, lists or stray symbols. */
    fun forSpeech(s: String): String = s
        .replace(Regex("```[\\s\\S]*?```"), " ")
        .replace(Regex("[*_#`>|~]"), "")
        .replace(Regex("^\\s*[-•]\\s*", RegexOption.MULTILINE), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}
