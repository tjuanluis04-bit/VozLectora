package com.vozlectora.app

import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat as AF
import android.media.AudioTrack
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.naman14.androidlame.LameBuilder
import kotlin.math.max
import kotlin.math.min

/**
 * Junta los fragmentos generados por TtsEngine (con sus pausas) en un solo
 * audio, lo reproduce con AudioTrack y lo puede exportar a un .mp3 real.
 */
class AudioPlayerExporter(private val context: Context) {

    private var audioTrack: AudioTrack? = null

    /** Concatena fragmentos de audio + silencios entre ellos según la pausa indicada. */
    fun ensamblar(fragmentos: List<Pair<FloatArray, Int>>, sampleRate: Int): FloatArray {
        var total = 0
        for ((audio, pausaMs) in fragmentos) {
            total += audio.size + (sampleRate * pausaMs / 1000)
        }
        val resultado = FloatArray(total)
        var pos = 0
        for ((audio, pausaMs) in fragmentos) {
            audio.copyInto(resultado, pos)
            pos += audio.size
            pos += sampleRate * pausaMs / 1000 // el resto ya queda en 0 (silencio)
        }
        return resultado
    }

    fun reproducir(audio: FloatArray, sampleRate: Int) {
        detener()
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AF.CHANNEL_OUT_MONO, AF.ENCODING_PCM_FLOAT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AF.Builder()
                    .setEncoding(AF.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AF.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBuf, audio.size * 4))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(audio, 0, audio.size, AudioTrack.WRITE_BLOCKING)
        track.play()
        audioTrack = track
    }

    fun detener() {
        audioTrack?.let {
            try { it.stop() } catch (_: Exception) {}
            it.release()
        }
        audioTrack = null
    }

    /** Convierte el audio float (-1..1) a PCM16 y lo codifica a MP3, guardándolo en Música/VozLectora. */
    fun exportarMp3(audio: FloatArray, sampleRate: Int, nombreArchivo: String): Boolean {
        val pcm16 = ShortArray(audio.size) { i ->
            (min(1f, max(-1f, audio[i])) * Short.MAX_VALUE).toInt().toShort()
        }

        val lame = LameBuilder()
            .setInSampleRate(sampleRate)
            .setOutChannels(1)
            .setOutBitrate(128)
            .setOutSampleRate(sampleRate)
            .setQuality(5)
            .build()

        // Tamaño de buffer recomendado por LAME: 1.25 * muestras + 7200
        val bufferMp3 = ByteArray((1.25 * pcm16.size).toInt() + 7200)
        val salidaMp3 = java.io.ByteArrayOutputStream()

        val bytesEsc = lame.encode(pcm16, null, pcm16.size, bufferMp3)
        if (bytesEsc > 0) salidaMp3.write(bufferMp3, 0, bytesEsc)
        val bytesFinales = lame.flush(bufferMp3)
        if (bytesFinales > 0) salidaMp3.write(bufferMp3, 0, bytesFinales)

        return guardarEnDispositivo(salidaMp3.toByteArray(), nombreArchivo)
    }

    private fun guardarEnDispositivo(datos: ByteArray, nombreArchivo: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val valores = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, nombreArchivo)
                    put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/VozLectora")
                }
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, valores) ?: return false
                resolver.openOutputStream(uri)?.use { it.write(datos) }
            } else {
                @Suppress("DEPRECATION")
                val carpeta = java.io.File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "VozLectora"
                ).apply { mkdirs() }
                java.io.File(carpeta, nombreArchivo).writeBytes(datos)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}
