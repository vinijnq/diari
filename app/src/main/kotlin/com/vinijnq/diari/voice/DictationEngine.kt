package com.vinijnq.diari.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.annotation.Keep
import java.io.IOException
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray

private const val RATE = 16_000
private const val BLOCK = 4096
internal const val RECORDING_MINUTES = 5

internal class RecordingStop {
    @Volatile
    var stopped = false
        private set

    fun stop() { stopped = true }
}

internal interface DictationEngine {
    val modelReady: Boolean
    suspend fun prepare(onProgress: suspend (Int) -> Unit)

    /** [onLevel] tells ten times a second how loud it is, from 0 to 1. */
    suspend fun dictate(
        stop: RecordingStop,
        onSeconds: suspend (Int) -> Unit,
        onLevel: suspend (Float) -> Unit,
        onDecoding: suspend () -> Unit,
    ): String
}

internal class DictationFailure(message: String) : IOException(message)

internal class AndroidDictation(private val context: Context) : DictationEngine {
    private val files = VoiceModel(context.filesDir)
    override val modelReady get() = files.isReady
    override suspend fun prepare(onProgress: suspend (Int) -> Unit) = files.download(onProgress)

    override suspend fun dictate(
        stop: RecordingStop,
        onSeconds: suspend (Int) -> Unit,
        onLevel: suspend (Float) -> Unit,
        onDecoding: suspend () -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val samples = ShortArray(RATE * 60 * RECORDING_MINUTES)
        try {
            val count = listen(samples, stop, onSeconds, onLevel)
            if (count < RATE / 5) return@withContext ""
            onDecoding()
            transcribe(samples, count)
        } finally {
            samples.fill(0)
        }
    }

    @SuppressLint("MissingPermission") // Guard here as well as in the UI: permission might have been revoked.
    private suspend fun listen(
        samples: ShortArray,
        stop: RecordingStop,
        onSeconds: suspend (Int) -> Unit,
        onLevel: suspend (Float) -> Unit,
    ): Int {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            throw DictationFailure("Permite o microfone nos ajustes do Android pra ditar.")
        }
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) throw DictationFailure("Não consegui abrir o microfone.")
        val microphone = AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
            )
            .setBufferSizeInBytes(maxOf(minimum * 2, BLOCK * 2))
            .build()
        try {
            if (microphone.state != AudioRecord.STATE_INITIALIZED) throw DictationFailure("Não consegui abrir o microfone.")
            currentCoroutineContext().ensureActive()
            if (stop.stopped) return 0
            microphone.startRecording()
            if (microphone.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw DictationFailure("O microfone não começou a gravar.")
            var lastFrame = SystemClock.elapsedRealtime()
            var count = 0
            var seconds = 0
            var heard = 0
            while (count < samples.size && !stop.stopped) {
                currentCoroutineContext().ensureActive()
                val n = microphone.read(samples, count, minOf(samples.size - count, BLOCK), AudioRecord.READ_NON_BLOCKING)
                if (n < 0) throw DictationFailure("O microfone parou de responder. Tenta gravar de novo.")
                if (n == 0) {
                    if (SystemClock.elapsedRealtime() - lastFrame > 5_000) {
                        throw DictationFailure("Não recebi áudio do microfone. Tenta gravar de novo.")
                    }
                    delay(20)
                } else {
                    lastFrame = SystemClock.elapsedRealtime()
                    count += n
                    if (count - heard >= RATE / 10) {
                        onLevel(loudness(samples, heard, count))
                        heard = count
                    }
                    val at = count / RATE
                    if (at != seconds) {
                        seconds = at
                        onSeconds(at)
                    }
                }
            }
            return count
        } finally {
            try {
                if (microphone.recordingState == AudioRecord.RECORDSTATE_RECORDING) microphone.stop()
            } finally {
                microphone.release()
            }
        }
    }

    private suspend fun transcribe(samples: ShortArray, count: Int): String {
        val handle = TinyAsrNative.open(files.model.absolutePath, files.vad.absolutePath)
        if (handle == 0L) {
            files.discard()
            throw DictationFailure("Não consegui abrir o modelo. Baixa de novo e tenta gravar.")
        }
        try {
            val text = StringBuilder()
            suspend fun drain() {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val words = TinyAsrNative.next(handle) ?: break
                    text.addModelWords(String(words, Charsets.UTF_8))
                }
            }
            for (offset in 0 until count step BLOCK) {
                currentCoroutineContext().ensureActive()
                TinyAsrNative.push(handle, samples, offset, minOf(count - offset, BLOCK))
                drain()
            }
            TinyAsrNative.finish(handle)
            drain()
            return text.toString()
        } finally {
            TinyAsrNative.close(handle)
        }
    }
}

/** How loud a stretch is, from 0 to 1, on a scale like the one of the ear: a whisper already shows. */
internal fun loudness(samples: ShortArray, from: Int, to: Int): Float {
    if (to <= from) return 0f
    var sum = 0.0
    for (i in from until to) sum += samples[i].toDouble() * samples[i]
    val decibels = 20 * log10(sqrt(sum / (to - from)) / Short.MAX_VALUE + 1e-6)
    return ((decibels + 55) / 45).toFloat().coerceIn(0f, 1f)
}

/** Reassemble the model's word units with its spacing. No correction, filtering or capitalization pass. */
internal fun StringBuilder.addModelWords(json: String) {
    val words = JSONArray(json)
    for (i in 0 until words.length()) {
        val word = words.getJSONObject(i)
        if (isNotEmpty() && !word.optBoolean("join")) append(' ')
        append(word.getString("text"))
    }
}

@Keep
internal object TinyAsrNative {
    init { System.loadLibrary("diari_tinyasr") }

    @JvmStatic external fun open(model: String, vad: String): Long
    @JvmStatic external fun push(handle: Long, pcm: ShortArray, offset: Int, count: Int)
    @JvmStatic external fun finish(handle: Long)
    @JvmStatic external fun next(handle: Long): ByteArray?
    @JvmStatic external fun close(handle: Long)
}
