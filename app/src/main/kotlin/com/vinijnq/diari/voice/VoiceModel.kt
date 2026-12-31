package com.vinijnq.diari.voice

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REVISION = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"
private const val SOURCE = "https://raw.githubusercontent.com/dkaraush/tinyasr/$REVISION/models/"

private data class Pack(val name: String, val compressed: Long, val uncompressed: Long, val hash: String)
private val speech = Pack("en-es-it-pt.tzf", 32_201_841, 36_923_569, "7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20")
private val silence = Pack("silero_vad.onnx", 1_936_861, 2_204_103, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13")
private val totalBytes = speech.compressed + silence.compressed
private val downloadLock = Mutex()

/** Version-pinned weights, never any user content. An interrupted download can't become a model. */
internal class VoiceModel(directory: File) {
    private val home = File(directory, "tinyasr/$REVISION")
    val model get() = File(home, speech.name)
    val vad get() = File(home, silence.name)
    val isReady get() = valid(speech) && valid(silence)

    suspend fun download(progress: suspend (Int) -> Unit) = withContext(Dispatchers.IO) {
        downloadLock.withLock {
            if (!home.isDirectory && !home.mkdirs()) throw IOException("Model directory unavailable")
            var finished = 0L
            for (pack in listOf(speech, silence)) {
                if (!valid(pack)) fetch(pack) { progress(((finished + it) * 100 / totalBytes).toInt()) }
                finished += pack.compressed
                progress((finished * 100 / totalBytes).toInt())
            }
        }
    }

    suspend fun discard() = downloadLock.withLock {
        model.delete()
        vad.delete()
        Unit
    }

    private fun valid(pack: Pack) = File(home, pack.name).let { it.isFile && it.length() == pack.uncompressed }

    private suspend fun fetch(pack: Pack, progress: suspend (Long) -> Unit) {
        val target = File(home, pack.name)
        val archive = File(home, pack.name + ".gz.part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            val connection = URI.create(SOURCE + pack.name + ".gz").toURL().openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("Accept-Encoding", "identity")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("Model download failed")
                val copied = connection.inputStream.use { input ->
                    archive.outputStream().use { output ->
                        var copied = 0L
                        var lastProgress = -1L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            copied += n
                            if (copied > pack.compressed) throw IOException("Unexpected model size")
                            digest.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                            val percent = copied * 100 / totalBytes
                            if (percent != lastProgress) {
                                progress(copied)
                                lastProgress = percent
                            }
                        }
                        copied
                    }
                }
                if (copied != pack.compressed || digest.digest().joinToString("") { "%02x".format(it) } != pack.hash) {
                    throw IOException("Incorrect model file")
                }
            } finally {
                connection.disconnect()
            }

            val staged = File(home, pack.name + ".part")
            try {
                val count = GZIPInputStream(archive.inputStream().buffered()).use { input ->
                    staged.outputStream().use { output ->
                        var count = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            count += n
                            if (count > pack.uncompressed) throw IOException("Unexpected extracted model size")
                            output.write(buffer, 0, n)
                        }
                        count
                    }
                }
                currentCoroutineContext().ensureActive()
                if (count != pack.uncompressed || !staged.renameTo(target)) throw IOException("Model installation failed")
            } finally {
                staged.delete()
            }
        } finally {
            archive.delete()
        }
    }
}
