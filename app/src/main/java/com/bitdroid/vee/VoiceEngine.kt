package com.bitdroid.vee

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.content.Intent
import android.os.Bundle
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Vee's voice. Speech-to-text via Android's SpeechRecognizer; text-to-speech via sherpa-onnx
 * (offline neural VITS, the cute "hfc_female" Piper model). The model ships in assets and is
 * copied to internal storage on first run (espeak-ng-data must live on the filesystem).
 */
class VoiceEngine(private val ctx: Context) {

    private var tts: OfflineTts? = null
    private var track: AudioTrack? = null
    @Volatile var ready = false; private set
    // speed: higher = faster. A touch quick reads as more upbeat/cute.
    var speed = 1.08f

    fun initTts(scope: CoroutineScope, onReady: () -> Unit = {}) {
        if (tts != null) { onReady(); return }
        scope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(ctx.filesDir, "vee-voice")
                if (!File(dir, "model.onnx").exists()) copyAssetDir("vee-voice", dir)
                val vits = OfflineTtsVitsModelConfig(
                    model = File(dir, "model.onnx").absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = File(dir, "espeak-ng-data").absolutePath,
                    lengthScale = 0.92f, // <1 = a little faster/brighter
                )
                val model = OfflineTtsModelConfig(vits = vits, numThreads = 2, debug = false)
                tts = OfflineTts(config = OfflineTtsConfig(model = model))
                ready = true
            }.onFailure { it.printStackTrace() }
            withContext(Dispatchers.Main) { onReady() }
        }
    }

    fun speak(scope: CoroutineScope, text: String, onDone: () -> Unit = {}) {
        if (text.isBlank()) { onDone(); return }
        scope.launch(Dispatchers.IO) {
            // the model can still be loading on the first summon — wait for it so she's audible
            var waited = 0
            while (tts == null && waited < 8000) { delay(100); waited += 100 }
            val engine = tts
            if (engine == null) { withContext(Dispatchers.Main) { onDone() }; return@launch }
            runCatching {
                val audio = engine.generate(text = text, sid = 0, speed = speed)
                playPcm(audio.samples, audio.sampleRate)
            }.onFailure { it.printStackTrace() }
            withContext(Dispatchers.Main) { onDone() }
        }
    }

    private fun playPcm(samples: FloatArray, sampleRate: Int) {
        // float [-1,1] -> 16-bit PCM. Float output is silent on most phones; PCM16 plays everywhere.
        val pcm = ShortArray(samples.size)
        for (i in samples.indices) {
            val v = samples[i] * 32767f
            pcm[i] = when {
                v > 32767f -> 32767
                v < -32768f -> -32768
                else -> v.toInt().toShort()
            }
        }
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val buf = maxOf(min, pcm.size * 2)
        val t = AudioTrack(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            AudioFormat.Builder().setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            buf, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
        track?.release(); track = t
        runCatching { t.setVolume(AudioTrack.getMaxVolume()) }
        t.play()
        var off = 0
        while (off < pcm.size) {
            val n = t.write(pcm, off, pcm.size - off)
            if (n <= 0) break
            off += n
        }
        runCatching { t.stop() }; t.release()
        if (track === t) track = null
    }

    private fun copyAssetDir(assetPath: String, outDir: File) {
        val am = ctx.assets
        val children = am.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            outDir.parentFile?.mkdirs()
            am.open(assetPath).use { input -> outDir.outputStream().use { input.copyTo(it) } }
            return
        }
        outDir.mkdirs()
        for (c in children) copyAssetDir("$assetPath/$c", File(outDir, c))
    }

    // ---- speech to text ----
    private var recognizer: SpeechRecognizer? = null

    fun listen(onPartial: (String) -> Unit, onFinal: (String) -> Unit, onError: (Int) -> Unit) {
        stopListening()
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { onError(-1); return }
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                onFinal(t)
            }
            override fun onPartialResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (t.isNotBlank()) onPartial(t)
            }
            override fun onError(e: Int) = onError(e)
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(i: Int, b: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            // give the user a beat to start and to finish talking before it gives up
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        r.startListening(intent)
    }

    fun stopListening() {
        recognizer?.runCatching { stopListening(); destroy() }
        recognizer = null
    }

    fun release() {
        stopListening()
        track?.runCatching { release() }; track = null
        tts?.runCatching { release() }; tts = null
        ready = false
    }
}
