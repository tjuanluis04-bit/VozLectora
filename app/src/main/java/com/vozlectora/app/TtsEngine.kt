package com.vozlectora.app

import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File

/**
 * Envoltorio sobre el motor offline de sherpa-onnx (modelos Piper/VITS),
 * que es lo que da voces neuronales naturales, con pausas correctas,
 * corriendo 100% en el celular sin conexión.
 */
class TtsEngine {

    private var tts: OfflineTts? = null
    private var vozCargadaId: String? = null

    val sampleRate: Int
        get() = tts?.sampleRate() ?: 22050

    fun cargarVoz(carpetaVoz: File, voiceId: String, voiceManager: VoiceManager) {
        if (vozCargadaId == voiceId && tts != null) return

        val onnx = voiceManager.buscarOnnx(carpetaVoz)
            ?: error("No se encontró el modelo .onnx de la voz en ${carpetaVoz.path}")
        val tokens = voiceManager.buscarTokens(carpetaVoz)
            ?: error("Falta tokens.txt para esta voz (y no se pudo generar desde su config)")
        val dataDir = voiceManager.buscarEspeakData(carpetaVoz)

        val vitsConfig = OfflineTtsVitsModelConfig(
            model = onnx.absolutePath,
            lexicon = "",
            tokens = tokens.absolutePath,
            dataDir = dataDir?.absolutePath ?: "",
            noiseScale = 0.667f,
            noiseScaleW = 0.8f,
            lengthScale = 1.0f,
        )
        val modelConfig = OfflineTtsModelConfig(
            vits = vitsConfig,
            numThreads = 2,
            debug = false,
            provider = "cpu",
        )
        val config = OfflineTtsConfig(
            model = modelConfig,
            ruleFsts = "",
            ruleFars = "",
            maxNumSentences = 1,
        )

        liberar()
        tts = OfflineTts(config = config)
        vozCargadaId = voiceId
    }

    /** Genera el audio (PCM float, -1f a 1f) de un fragmento de texto. */
    fun generar(texto: String, velocidad: Float = 1.0f, speakerId: Int = 0): FloatArray {
        val motor = tts ?: error("La voz no está cargada todavía")
        return motor.generate(text = texto, sid = speakerId, speed = velocidad).samples
    }

    fun liberar() {
        tts?.release()
        tts = null
        vozCargadaId = null
    }
}
