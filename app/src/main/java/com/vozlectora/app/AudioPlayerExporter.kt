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
 * Reproduce audio en modo streaming (para que empiece casi al instante y
 * soporte textos largos sin acumular todo en memoria) y exporta a MP3.
 */
class AudioPlayerExporter(private val context: Context) {

    private var audioTrack: AudioTrack? = null

    /** Prepara la reproducción en streaming a la tasa de muestreo indicada. */
    fun iniciarStream(sampleRate: Int) {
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
            .setBufferSizeInBytes(max(minBuf, sampleRate * 4)) // ~1s de buffer
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track.play()
        audioTrack = track
    }

    /** Escribe un fragmento de audio (float -1..1) al stream en reproducción. */
    fun escribirFragmento(audio: FloatArray) {
        audioTrack?.write(audio, 0, audio.size, AudioTrack.WRITE_BLOCKING)
    }

    /** Escribe silencio (para la pausa entre frases) al stream en reproducción. */
    fun escribirSilencio(pausaMs: Int, sampleRate: Int) {
        if (pausaMs <= 0) return
        val muestras = sampleRate * pausaMs / 1000
        if (muestras > 0) audioTrack?.write(FloatArray(muestras), 0, muestras, AudioTrack.WRITE_BLOCKING)
    }

    fun detener() {
        audioTrack?.let {
            try { it.pause(); it.flush(); it.stop() } catch (_: Exception) {}
            it.release()
        }
        audioTrack = null
    }

    /** Convierte fragmentos (audio + pausa) a PCM16 y los codifica a MP3, guardándolo en Música/VozLectora. */
    fun exportarMp3(fragmentos: List<Pair<FloatArray, Int>>, sampleRate: Int, nombreArchivo: String): String? {
        val lame = LameBuilder()
            .setInSampleRate(sampleRate)
            .setOutChannels(1)
            .setOutBitrate(128)
            .setOutSampleRate(sampleRate)
            .setQuality(5)
            .build()

        val bufferEntradaMax = 8192
        val bufferMp3 = ByteArray((1.25 * bufferEntradaMax).toInt() + 7200)
        val salidaMp3 = java.io.ByteArrayOutputStream()
        val pcmTemp = ShortArray(bufferEntradaMax)

        fun codificarBloque(bloque: ShortArray, cantidad: Int) {
            var offset = 0
            while (offset < cantidad) {
                val n = min(bufferEntradaMax, cantidad - offset)
                for (i in 0 until n) pcmTemp[i] = bloque[offset + i]
                val bytesEsc = lame.encode(pcmTemp, null, n, bufferMp3)
                if (bytesEsc > 0) salidaMp3.write(bufferMp3, 0, bytesEsc)
                offset += n
            }
        }

        for ((audio, pausaMs) in fragmentos) {
            val pcm = ShortArray(audio.size) { i -> (min(1f, max(-1f, audio[i])) * Short.MAX_VALUE).toInt().toShort() }
            codificarBloque(pcm, pcm.size)
            val muestrasSilencio = sampleRate * pausaMs / 1000
            if (muestrasSilencio > 0) codificarBloque(ShortArray(muestrasSilencio), muestrasSilencio)
        }

        val bytesFinales = lame.flush(bufferMp3)
        if (bytesFinales > 0) salidaMp3.write(bufferMp3, 0, bytesFinales)

        return guardarEnDispositivo(salidaMp3.toByteArray(), nombreArchivo)
    }

    /** Devuelve null si se guardó bien, o un mensaje de error si algo falló. */
    private fun guardarEnDispositivo(datos: ByteArray, nombreArchivo: String): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val valores = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, nombreArchivo)
                    put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/VozLectora")
                }
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, valores)
                    ?: return "No se pudo crear el archivo en Música/VozLectora"
                resolver.openOutputStream(uri)?.use { it.write(datos) }
                    ?: return "No se pudo abrir el archivo para escribir"
            } else {
                @Suppress("DEPRECATION")
                val carpeta = java.io.File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "VozLectora"
                ).apply { mkdirs() }
                java.io.File(carpeta, nombreArchivo).writeBytes(datos)
            }
            null
        } catch (e: SecurityException) {
            "Falta permiso de almacenamiento: ${e.message}"
        } catch (e: Exception) {
            "Error al guardar: ${e.message}"
        }
    }
}
