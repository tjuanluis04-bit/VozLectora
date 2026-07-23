package com.vozlectora.app

import android.content.Context
import android.net.Uri
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Descarga/descomprime voces del catálogo y permite importar zips de voces
 * Piper (modelo .onnx + config .json/.yaml) que el usuario ya tenga descargados.
 */
class VoiceManager(private val context: Context) {

    private val voicesDir: File
        get() = File(context.filesDir, "voces").apply { mkdirs() }

    fun carpetaDeVoz(voiceId: String): File = File(voicesDir, voiceId)

    fun estaInstalada(voice: Voice): Boolean {
        val dir = carpetaDeVoz(voice.id)
        return buscarOnnx(dir) != null
    }

    fun buscarOnnx(dir: File): File? =
        if (dir.exists()) dir.walkTopDown().firstOrNull { it.isFile && it.extension == "onnx" } else null

    fun buscarTokens(dir: File): File? =
        if (dir.exists()) dir.walkTopDown().firstOrNull { it.isFile && it.name == "tokens.txt" } else null

    fun buscarEspeakData(dir: File): File? =
        if (dir.exists()) dir.walkTopDown().firstOrNull { it.isDirectory && it.name == "espeak-ng-data" } else null

    /** Descarga una voz del catálogo (paquete .tar.bz2 de sherpa-onnx) y la descomprime. */
    fun descargarVozDelCatalogo(voice: Voice, onProgreso: (Int) -> Unit) {
        val url = voice.downloadUrl ?: error("Esta voz no tiene URL de descarga")
        val destino = carpetaDeVoz(voice.id)
        destino.mkdirs()

        val conexion = URL(url).openConnection()
        val total = conexion.contentLengthLong

        conexion.getInputStream().use { input ->
            BZip2CompressorInputStream(input).use { bzip ->
                TarArchiveInputStream(bzip).use { tar ->
                    var leidos = 0L
                    var entrada = tar.nextTarEntry
                    while (entrada != null) {
                        val nombreRelativo = entrada.name.substringAfter('/', entrada.name)
                        if (!entrada.isDirectory && nombreRelativo.isNotBlank()) {
                            val archivoSalida = File(destino, nombreRelativo)
                            archivoSalida.parentFile?.mkdirs()
                            archivoSalida.outputStream().use { out -> tar.copyTo(out) }
                        }
                        leidos += entrada.size
                        if (total > 0) onProgreso(((leidos * 100) / total).toInt().coerceIn(0, 100))
                        entrada = tar.nextTarEntry
                    }
                }
            }
        }
        PiperConfigUtils.asegurarTokens(destino)
    }

    /**
     * Importa un zip de voz Piper elegido por el usuario (contiene un .onnx y su
     * config .json o .yaml, y opcionalmente espeak-ng-data/).
     * Devuelve la Voice creada o null si el zip no tiene un modelo válido.
     */
    fun importarVozDesdeZip(uri: Uri, nombreVisible: String, gender: Gender): Voice? {
        val id = "importada-" + nombreVisible.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val destino = carpetaDeVoz(id)
        destino.mkdirs()

        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zip ->
                var entrada = zip.nextEntry
                while (entrada != null) {
                    val nombre = File(entrada.name).name
                    if (!entrada.isDirectory && nombre.isNotBlank()) {
                        val archivoSalida = if (entrada.name.contains("espeak-ng-data")) {
                            File(File(destino, "espeak-ng-data").apply { mkdirs() }, nombre)
                        } else {
                            File(destino, nombre)
                        }
                        archivoSalida.outputStream().use { out -> zip.copyTo(out) }
                    }
                    entrada = zip.nextEntry
                }
            }
        }

        if (buscarOnnx(destino) != null) {
            PiperConfigUtils.asegurarTokens(destino)
        }

        return if (buscarOnnx(destino) != null) {
            Voice(id = id, displayName = nombreVisible, language = "Importada", gender = gender, isImported = true)
        } else {
            destino.deleteRecursively()
            null
        }
    }

    fun listarVocesImportadas(): List<Voice> =
        voicesDir.listFiles()?.filter { it.isDirectory && it.name.startsWith("importada-") }
            ?.mapNotNull { dir ->
                if (buscarOnnx(dir) != null) {
                    Voice(
                        id = dir.name,
                        displayName = dir.name.removePrefix("importada-").replace('-', ' '),
                        language = "Importada",
                        gender = Gender.MASCULINO,
                        isImported = true,
                    )
                } else null
            } ?: emptyList()
}
