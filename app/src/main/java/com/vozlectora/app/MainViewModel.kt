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

    private val _estado = MutableStateFlow(
        EstadoUi(voces = VoiceCatalog.voces + voiceManager.listarVocesImportadas())
    )
    val estado: StateFlow<EstadoUi> = _estado

    fun actualizarTexto(nuevo: String) {
        _estado.value = _estado.value.copy(texto = nuevo)
    }

    fun seleccionarVoz(voz: Voice) {
        _estado.value = _estado.value.copy(vozSeleccionada = voz)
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

    private suspend fun generarAudioCompleto(): Pair<FloatArray, Int>? {
        val estadoActual = _estado.value
        val voz = estadoActual.vozSeleccionada
        if (estadoActual.texto.isBlank()) return null
        if (!asegurarVozLista(voz)) return null

        ttsEngine.cargarVoz(carpetaDe(voz), voz.id, voiceManager)
        val fragmentos = TextChunker.dividir(estadoActual.texto)
        val generados = fragmentos.map { frag -> ttsEngine.generar(frag.texto) to frag.pausaMs }
        val sr = ttsEngine.sampleRate
        val audioCompleto = playerExporter.ensamblar(generados, sr)
        return audioCompleto to sr
    }

    fun reproducir() {
        viewModelScope.launch(Dispatchers.Default) {
            _estado.value = _estado.value.copy(reproduciendo = true)
            try {
                val resultado = generarAudioCompleto()
                if (resultado != null) {
                    val (audio, sr) = resultado
                    playerExporter.reproducir(audio, sr)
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
                val resultado = generarAudioCompleto()
                if (resultado != null) {
                    val (audio, sr) = resultado
                    val ok = playerExporter.exportarMp3(audio, sr, nombreArchivo)
                    _estado.value = _estado.value.copy(
                        mensaje = if (ok) "Guardado en Música/VozLectora/$nombreArchivo"
                        else "No se pudo guardar el mp3"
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
