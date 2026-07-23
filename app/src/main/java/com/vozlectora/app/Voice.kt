package com.vozlectora.app

enum class Gender { MASCULINO, FEMENINO }

/**
 * Representa una voz disponible en la app.
 *
 * - Las voces del catálogo (isImported = false) se descargan la primera vez
 *   que se usan, desde los releases públicos de sherpa-onnx (modelos Piper/VITS).
 * - Las voces importadas (isImported = true) vienen de un zip que el propio
 *   usuario agrega desde el catálogo abierto de voces Piper.
 */
data class Voice(
    val id: String,
    val displayName: String,
    val language: String,
    val gender: Gender,
    val downloadUrl: String? = null,
    val isImported: Boolean = false,
)

object VoiceCatalog {
    // Todas las voces vienen del catálogo abierto (licencia MIT) de modelos
    // Piper convertidos a ONNX y publicados por el proyecto sherpa-onnx:
    // https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models
    // https://k2-fsa.github.io/sherpa/onnx/tts/all/  (catálogo completo, por si quieres agregar más)
    private const val BASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"

    val voces: List<Voice> = listOf(
        // Español (España)
        Voice("es_ES-davefx-medium", "Dave · España", "Español (España)", Gender.MASCULINO,
            BASE + "vits-piper-es_ES-davefx-medium.tar.bz2"),
        Voice("es_ES-carlfm-x_low", "Carl · España", "Español (España)", Gender.MASCULINO,
            BASE + "vits-piper-es_ES-carlfm-x_low.tar.bz2"),
        Voice("es_ES-mls_9972-low", "Voz 9972 · España", "Español (España)", Gender.FEMENINO,
            BASE + "vits-piper-es_ES-mls_9972-low.tar.bz2"),
        Voice("es_ES-mls_10246-low", "Voz 10246 · España", "Español (España)", Gender.MASCULINO,
            BASE + "vits-piper-es_ES-mls_10246-low.tar.bz2"),
        Voice("es_ES-sharvard-medium", "Sharvard · España", "Español (España)", Gender.MASCULINO,
            BASE + "vits-piper-es_ES-sharvard-medium.tar.bz2"),
        // Español (México)
        Voice("es_MX-ald-medium", "Ald · México", "Español (México)", Gender.MASCULINO,
            BASE + "vits-piper-es_MX-ald-medium.tar.bz2"),
        Voice("es_MX-claude-high", "Claude · México", "Español (México)", Gender.FEMENINO,
            BASE + "vits-piper-es_MX-claude-high.tar.bz2"),
        // Inglés (para quien lo necesite)
        Voice("en_US-amy-medium", "Amy · Inglés (US)", "English (US)", Gender.FEMENINO,
            BASE + "vits-piper-en_US-amy-medium.tar.bz2"),
        Voice("en_US-ryan-medium", "Ryan · Inglés (US)", "English (US)", Gender.MASCULINO,
            BASE + "vits-piper-en_US-ryan-medium.tar.bz2"),
        Voice("en_GB-alan-medium", "Alan · Inglés (UK)", "English (UK)", Gender.MASCULINO,
            BASE + "vits-piper-en_GB-alan-medium.tar.bz2"),
    )
}
