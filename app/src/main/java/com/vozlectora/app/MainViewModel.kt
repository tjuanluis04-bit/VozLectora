package com.vozlectora.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class EstadoUi(
    val texto: String = "",
    val voces: List<Voice> = VoiceCatalog.voces,
    val vozSeleccionada: Voice = VoiceCatalog.voces.first(),
    val velocidad: Float = 1.0f,
    val pausas: TextChunker.ConfigPausas = TextChunker.ConfigPausas(),
    val reproduciendo: Boolean = false,
    val descargando: Boolean = false,
    val progresoDescarga: Int = 0,
    val exportando: Boolean = false,
    val mensaje: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val voiceManager = VoiceManager(application)
    private val ttsEngine = TtsEngine()
    private val playerExporter = AudioPlayerExporter(application)

    // Caché del último audio generado, para no volver a sintetizar si no cambió nada.
    private var cacheFragmentos: List<Pair<FloatArray, Int>>? = null
    private var cacheFirma: String? = null
    private var cacheSampleRate: Int = 22050

    private val _estado = MutableStateFlow(
        EstadoUi(voces = VoiceCatalog.voces + voiceManager.listarVocesImportadas())
    )
    val estado: StateFlow<EstadoUi> = _estado

    private fun firmaActual(estado: EstadoUi) =
        "${estado.texto}|${estado.vozSeleccionada.id}|${estado.velocidad}|${estado.pausas}"

    fun actualizarTexto(nuevo: String) {
        _estado.value = _estado.value.copy(texto = nuevo)
    }

    fun seleccionarVoz(voz: Voice) {
        _estado.value = _estado.value.copy(vozSeleccionada = voz)
    }

    fun actualizarVelocidad(nueva: Float) {
        _estado.value = _estado.value.copy(velocidad = nueva)
    }

    fun actualizarPausas(nuevas: TextChunker.ConfigPausas) {
        _estado.value = _estado.value.copy(pausas = nuevas)
    }

    fun importarVoz(uri: Uri, nombre: String, gender: Gender) {
        viewModelScope.launch(Dispatchers.IO) {
            val voz = voiceManager.importarVozDesdeZip(uri, nombre, gender)
            if (voz != null) {
                _estado.value = _estado.value.copy(
                    voces = _estado.value.voces + voz,
                    mensaje = "Voz \"$nombre\" importada correctamente",
                )
            } else {
                _estado.value = _estado.value.copy(
                    mensaje = "No se encontró un modelo .onnx válido en ese zip",
                )
            }
        }
    }

    fun limpiarMensaje() {
        _estado.value = _estado.value.copy(mensaje = null)
    }

    private fun carpetaDe(voz: Voice) = voiceManager.carpetaDeVoz(voz.id)

    private suspend fun asegurarVozLista(voz: Voice): Boolean {
        if (voz.isImported || voiceManager.estaInstalada(voz)) return true
        _estado.value = _estado.value.copy(descargando = true, progresoDescarga = 0)
        return try {
            voiceManager.descargarVozDelCatalogo(voz) { progreso ->
                _estado.value = _estado.value.copy(progresoDescarga = progreso)
            }
            true
        } catch (e: Exception) {
            _estado.value = _estado.value.copy(mensaje = "No se pudo descargar la voz: ${e.message}")
            false
        } finally {
            _estado.value = _estado.value.copy(descargando = false)
        }
    }

    /**
     * Genera el audio fragmento por fragmento. Si [onFragmento] no es null, cada
     * fragmento se entrega apenas está listo (para reproducir en streaming sin
     * esperar a que todo el texto termine de sintetizarse). Si el texto/voz/
     * velocidad/pausas no cambiaron desde la última vez, reutiliza la caché en
     * vez de volver a sintetizar (así "reproducir otra vez" es instantáneo).
     */
    private suspend fun obtenerOFragmentar(onFragmento: ((FloatArray) -> Unit)?): Pair<List<Pair<FloatArray, Int>>, Int>? {
        val estadoActual = _estado.value
        if (estadoActual.texto.isBlank()) return null
        val voz = estadoActual.vozSeleccionada
        val firma = firmaActual(estadoActual)

        if (cacheFirma == firma && cacheFragmentos != null) {
            cacheFragmentos!!.forEach { (audio, _) -> onFragmento?.invoke(audio) }
            return cacheFragmentos!! to cacheSampleRate
        }

        if (!asegurarVozLista(voz)) return null
        ttsEngine.cargarVoz(carpetaDe(voz), voz.id, voiceManager)
        val sr = ttsEngine.sampleRate
        val fragmentosTexto = TextChunker.dividir(estadoActual.texto, estadoActual.pausas)
        val nuevos = mutableListOf<Pair<FloatArray, Int>>()
        for (frag in fragmentosTexto) {
            val audio = ttsEngine.generar(frag.texto, estadoActual.velocidad)
            onFragmento?.invoke(audio)
            nuevos.add(audio to frag.pausaMs)
        }
        cacheFragmentos = nuevos
        cacheFirma = firma
        cacheSampleRate = sr
        return nuevos to sr
    }

    fun reproducir() {
        viewModelScope.launch(Dispatchers.Default) {
            _estado.value = _estado.value.copy(reproduciendo = true)
            try {
                // Necesitamos el sample rate antes de poder ir escribiendo al stream,
                // así que si no hay caché, cargamos la voz primero para obtenerlo.
                val estadoActual = _estado.value
                val firma = firmaActual(estadoActual)
                val sr = if (cacheFirma == firma && cacheFragmentos != null) {
                    cacheSampleRate
                } else {
                    val voz = estadoActual.vozSeleccionada
                    if (!asegurarVozLista(voz)) return@launch
                    ttsEngine.cargarVoz(carpetaDe(voz), voz.id, voiceManager)
                    ttsEngine.sampleRate
                }
                playerExporter.iniciarStream(sr)

                if (cacheFirma == firma && cacheFragmentos != null) {
                    cacheFragmentos!!.forEach { (audio, pausaMs) ->
                        playerExporter.escribirFragmento(audio)
                        playerExporter.escribirSilencio(pausaMs, sr)
                    }
                } else {
                    val fragmentosTexto = TextChunker.dividir(estadoActual.texto, estadoActual.pausas)
                    val nuevos = mutableListOf<Pair<FloatArray, Int>>()
                    for (frag in fragmentosTexto) {
                        val audio = ttsEngine.generar(frag.texto, estadoActual.velocidad)
                        playerExporter.escribirFragmento(audio)
                        playerExporter.escribirSilencio(frag.pausaMs, sr)
                        nuevos.add(audio to frag.pausaMs)
                    }
                    cacheFragmentos = nuevos
                    cacheFirma = firma
                    cacheSampleRate = sr
                }
            } catch (e: Exception) {
                _estado.value = _estado.value.copy(mensaje = "Error al generar el audio: ${e.message}")
            } finally {
                _estado.value = _estado.value.copy(reproduciendo = false)
            }
        }
    }

    fun detener() {
        playerExporter.detener()
        _estado.value = _estado.value.copy(reproduciendo = false)
    }

    fun exportarMp3(nombreArchivo: String) {
        viewModelScope.launch(Dispatchers.Default) {
            _estado.value = _estado.value.copy(exportando = true)
            try {
                val resultado = obtenerOFragmentar(onFragmento = null)
                if (resultado != null) {
                    val (fragmentos, sr) = resultado
                    val error = playerExporter.exportarMp3(fragmentos, sr, nombreArchivo)
                    _estado.value = _estado.value.copy(
                        mensaje = error ?: "Guardado en Música/VozLectora/$nombreArchivo"
                    )
                }
            } catch (e: Exception) {
                _estado.value = _estado.value.copy(mensaje = "Error al exportar: ${e.message}")
            } finally {
                _estado.value = _estado.value.copy(exportando = false)
            }
        }
    }

    override fun onCleared() {
        ttsEngine.liberar()
        playerExporter.detener()
    }
}
