package com.aceraux.axus

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import kotlinx.coroutines.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.sqrt

object Whisper {
    private const val BASE = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main/"
    private val FICHIERS = listOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt")
    private var rec: OfflineRecognizer? = null

    fun dossier(ctx: Context) = File(ctx.filesDir, "whisper")

    fun pret(ctx: Context): Boolean =
        FICHIERS.all { nom -> File(dossier(ctx), nom).let { it.exists() && it.length() > 0 } }

    suspend fun telecharger(ctx: Context, progres: (Int) -> Unit): String? = withContext(Dispatchers.IO) {
        try {
            val d = dossier(ctx)
            d.mkdirs()
            for ((i, nom) in FICHIERS.withIndex()) {
                val f = File(d, nom)
                if (f.exists() && f.length() > 0) { progres((i + 1) * 100 / FICHIERS.size); continue }
                val tmp = File(d, "$nom.part")
                val c = URL(BASE + nom).openConnection() as HttpURLConnection
                c.connectTimeout = 20000
                c.readTimeout = 60000
                if (c.responseCode !in 200..299) return@withContext "Téléchargement impossible ($nom, code ${c.responseCode})"
                val total = c.contentLengthLong
                c.inputStream.use { ins ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        var lu = 0L
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            lu += n
                            if (total > 0) progres(((i * 100L + lu * 100 / total) / FICHIERS.size).toInt())
                        }
                    }
                }
                tmp.renameTo(f)
            }
            progres(100)
            null
        } catch (e: Exception) {
            "Téléchargement interrompu : " + (e.message ?: "")
        }
    }

    @Synchronized
    private fun charger(ctx: Context): OfflineRecognizer {
        rec?.let { return it }
        val d = dossier(ctx).absolutePath
        val cfg = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = "$d/tiny-encoder.int8.onnx",
                    decoder = "$d/tiny-decoder.int8.onnx",
                    language = "fr",
                    task = "transcribe",
                ),
                tokens = "$d/tiny-tokens.txt",
                numThreads = 2,
                modelType = "whisper",
            )
        )
        val r = OfflineRecognizer(config = cfg)
        rec = r
        return r
    }

    suspend fun prechauffer(ctx: Context) = withContext(Dispatchers.Default) { charger(ctx) }

    suspend fun transcrire(ctx: Context, pcm: FloatArray): String = withContext(Dispatchers.Default) {
        val r = charger(ctx)
        val s = r.createStream()
        s.acceptWaveform(pcm, 16000)
        r.decode(s)
        val t = r.getResult(s).text
        s.release()
        t.trim()
    }
}

object Ear {
    private const val SR = 16000

    private fun rms(b: ShortArray, n: Int): Float {
        var s = 0.0
        for (i in 0 until n) { val v = b[i] / 32768.0; s += v * v }
        return sqrt(s / maxOf(1, n)).toFloat()
    }

    @SuppressLint("MissingPermission")
    private fun creer(): AudioRecord? {
        return try {
            val min = AudioRecord.getMinBufferSize(SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (min <= 0) return null
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, SR, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, SR))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return null }
            try { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(r.audioSessionId)?.setEnabled(true) } catch (e: Exception) {}
            try { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(r.audioSessionId)?.setEnabled(true) } catch (e: Exception) {}
            r
        } catch (e: Exception) { null }
    }

    suspend fun ecouterPhrase(): FloatArray? = withContext(Dispatchers.IO) {
        val r = creer() ?: return@withContext null
        try {
            r.startRecording()
            val buf = ShortArray(1600)
            val chunks = ArrayList<ShortArray>()
            var bruit = 0f
            var n = 0
            var parle = false
            var silence = 0
            var voix = 0
            var attente = 0
            var total = 0
            while (isActive && total < 250) {
                val lu = r.read(buf, 0, buf.size)
                if (lu <= 0) { delay(10); continue }
                total++
                val e = rms(buf, lu)
                chunks.add(buf.copyOf(lu))
                if (n < 3) { bruit += e / 3f; n++; continue }
                val seuil = (bruit * 3f).coerceIn(0.02f, 0.06f)
                if (e > seuil) { parle = true; silence = 0; voix++ } else if (parle) silence++
                if (!parle) {
                    attente++
                    if (chunks.size > 5) chunks.removeAt(0)
                    if (attente > 120) return@withContext null
                }
                if (parle && silence >= 11) break
            }
            if (voix < 3) return@withContext null
            var taille = 0
            for (c in chunks) taille += c.size
            val out = FloatArray(taille)
            var k = 0
            for (c in chunks) for (v in c) { out[k++] = v / 32768f }
            out
        } finally {
            try { r.stop() } catch (e: Exception) {}
            r.release()
        }
    }

    suspend fun voixDetectee(): Boolean = withContext(Dispatchers.IO) {
        val r = creer() ?: return@withContext false
        try {
            r.startRecording()
            val buf = ShortArray(1280)
            var fort = 0
            while (isActive) {
                val lu = r.read(buf, 0, buf.size)
                if (lu <= 0) { delay(10); continue }
                if (rms(buf, lu) > 0.07f) fort++ else fort = 0
                if (fort >= 4) return@withContext true
            }
            false
        } finally {
            try { r.stop() } catch (e: Exception) {}
            r.release()
        }
    }
}
