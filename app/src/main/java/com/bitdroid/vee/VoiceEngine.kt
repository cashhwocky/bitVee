package com.bitdroid.vee

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/*
 * Vee's voice, shared by the whole app so it stays warm between summons.
 *  - Speaking: the cute neural voice (sherpa-onnx, offline). If it can't load for any reason,
 *    Android's own text-to-speech takes over so Vee is never silent. [status] says which one.
 *  - Listening: Android's SpeechRecognizer, with the mic level reported for the animation.
 */
object VoiceEngine {

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var neural: OfflineTts? = null
    @Volatile private var system: TextToSpeech? = null
    @Volatile private var systemReady = false
    @Volatile private var warming = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var stopFlag = false

    /** Shown in the Vee app so it's obvious which voice is in use (and why). */
    @Volatile var status: String = "Voice not started yet"; private set

    /** Little faster reads as more upbeat. */
    private const val SPEED = 1.08f

    /** Load the voice in the background. Safe to call as often as you like. */
    fun warm(ctx: Context) {
        val app = ctx.applicationContext
        if (neural != null || warming) return
        warming = true
        status = "Loading Vee's voice…"
        worker.execute {
            try {
                val dir = File(app.filesDir, "vee-voice")
                val marker = File(dir, ".copied-v2")
                if (!marker.exists()) {
                    dir.deleteRecursively()
                    copyAssetDir(app, "vee-voice", dir)
                    marker.writeText("ok")
                }
                val vits = OfflineTtsVitsModelConfig(
                    model = File(dir, "model.onnx").absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = File(dir, "espeak-ng-data").absolutePath,
                    lengthScale = 0.92f,
                )
                val tts = OfflineTts(config = OfflineTtsConfig(model = OfflineTtsModelConfig(vits = vits, numThreads = 2)))
                neural = tts
                status = "Vee's voice (neural, offline)"
            } catch (t: Throwable) {
                t.printStackTrace()
                status = "Neural voice failed (${t.javaClass.simpleName}: ${t.message ?: "no details"}), using Android's voice"
                main.post { startSystemTts(app) }
            } finally {
                warming = false
            }
        }
    }

    private fun startSystemTts(app: Context) {
        if (system != null) return
        system = TextToSpeech(app) { ok ->
            if (ok == TextToSpeech.SUCCESS) {
                system?.language = Locale.US
                system?.setPitch(1.25f)
                system?.setSpeechRate(1.05f)
                systemReady = true
            } else {
                status = "No voice available (Android text-to-speech failed too)"
            }
        }
    }

    /** Say [text]; [onDone] runs on the main thread once the audio has really finished. */
    fun speak(ctx: Context, text: String, onDone: () -> Unit = {}) {
        val spoken = SpeechText.spoken(text)
        if (spoken.isBlank()) { onDone(); return }
        warm(ctx)
        stopFlag = false
        worker.execute {
            // the voice may still be loading on the very first summon: give it a moment
            var waited = 0
            while (neural == null && !systemReady && waited < 10_000 && !stopFlag) { Thread.sleep(100); waited += 100 }
            val n = neural
            if (n != null && !stopFlag) {
                try {
                    val audio = n.generate(text = spoken, sid = 0, speed = SPEED)
                    play(audio.samples, audio.sampleRate)
                } catch (t: Throwable) {
                    t.printStackTrace()
                    status = "Neural voice error (${t.javaClass.simpleName}), using Android's voice"
                    neural = null
                    main.post { startSystemTts(ctx.applicationContext) }
                    speakSystem(spoken)
                }
            } else if (systemReady && !stopFlag) {
                speakSystem(spoken)
            }
            main.post(onDone)
        }
    }

    /** Android TTS, blocking this worker thread until it's done talking. */
    private fun speakSystem(text: String) {
        val tts = system ?: return
        val finished = CountDownLatch(1)
        val id = "vee-" + SystemClock.uptimeMillis()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finished.countDown() }
            @Deprecated("old API") override fun onError(utteranceId: String?) { finished.countDown() }
            override fun onError(utteranceId: String?, errorCode: Int) { finished.countDown() }
        })
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        val until = SystemClock.uptimeMillis() + 20_000
        while (!stopFlag && SystemClock.uptimeMillis() < until) {
            if (finished.await(100, TimeUnit.MILLISECONDS)) break
        }
    }

    private fun play(samples: FloatArray, sampleRate: Int) {
        // float [-1,1] -> 16-bit PCM (plays on every phone)
        val pcm = ShortArray(samples.size)
        for (i in samples.indices) {
            val v = samples[i] * 32767f
            pcm[i] = when { v > 32767f -> 32767; v < -32768f -> -32768; else -> v.toInt().toShort() }
        }
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            AudioFormat.Builder().setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            maxOf(min, sampleRate / 2 * 2), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        track = t
        try {
            t.play()
            var off = 0
            while (off < pcm.size && !stopFlag) {
                val n = t.write(pcm, off, minOf(4096, pcm.size - off))
                if (n <= 0) break
                off += n
            }
            // THE fix: wait until the speaker has actually played every sample before releasing.
            // (Releasing right after write() cut the audio off before it started: silent Vee.)
            val frames = pcm.size
            val deadline = SystemClock.uptimeMillis() + frames * 1000L / sampleRate + 1500
            while (!stopFlag && t.playbackHeadPosition < frames && SystemClock.uptimeMillis() < deadline) {
                Thread.sleep(15)
            }
        } finally {
            runCatching { t.stop() }
            runCatching { t.release() }
            if (track === t) track = null
        }
    }

    /** Cut Vee off mid-sentence (e.g. you tapped to talk again). */
    fun shutUp() {
        stopFlag = true
        runCatching { system?.stop() }
    }

    private fun copyAssetDir(ctx: Context, assetPath: String, out: File) {
        val am = ctx.assets
        val children = am.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            out.parentFile?.mkdirs()
            am.open(assetPath).use { input -> out.outputStream().use { input.copyTo(it) } }
            return
        }
        out.mkdirs()
        for (c in children) copyAssetDir(ctx, "$assetPath/$c", File(out, c))
    }

    // ---- listening ----

    class Ears(private val ctx: Context) {
        private var recognizer: SpeechRecognizer? = null
        private var serial = 0

        fun listen(
            onLevel: (Float) -> Unit,
            onPartial: (String) -> Unit,
            onFinal: (String) -> Unit,
            onError: (Int) -> Unit,
        ) {
            stop()
            if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { onError(SpeechRecognizer.ERROR_CLIENT); return }
            val id = serial
            val r = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onResults(b: Bundle?) {
                    if (id != serial) return
                    onLevel(0f)
                    onFinal(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                }
                override fun onPartialResults(b: Bundle?) {
                    if (id != serial) return
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (t.isNotBlank()) onPartial(t)
                }
                override fun onError(e: Int) { if (id == serial) { onLevel(0f); onError(e) } }
                // rms is roughly -2..10 dB; squash it to 0..1 for the animation
                override fun onRmsChanged(v: Float) { if (id == serial) onLevel(((v + 2f) / 12f).coerceIn(0f, 1f)) }
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { onLevel(0f) }
                override fun onEvent(i: Int, b: Bundle?) {}
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            })
        }

        fun stop() {
            serial++
            recognizer?.runCatching { cancel(); destroy() }
            recognizer = null
        }
    }
}
