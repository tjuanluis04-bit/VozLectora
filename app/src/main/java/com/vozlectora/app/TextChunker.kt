package com.vozlectora.app

/**
 * Divide un texto largo en fragmentos cortos (mejor para el motor de síntesis)
 * y calcula la pausa de silencio que debe ir después de cada uno, según el
 * signo de puntuación que lo separa del siguiente fragmento. Las duraciones
 * de pausa son configurables por el usuario (ver ConfigPausas).
 */
object TextChunker {

    data class Fragmento(val texto: String, val pausaMs: Int)

    data class ConfigPausas(
        val punto: Int = 450,
        val coma: Int = 180,
        val puntoYComa: Int = 320,
        val dosPuntos: Int = 320,
        val comillas: Int = 250,
        val saltoDeLinea: Int = 550,
        val finSinPuntuacion: Int = 300,
    )

    private val regex = Regex("([^.!?;:,\"\\n]+)([.!?;:,\"\\n]|$)")

    fun dividir(texto: String, config: ConfigPausas = ConfigPausas()): List<Fragmento> {
        val resultado = mutableListOf<Fragmento>()
        val limpio = texto.replace("\r\n", "\n").trim()
        if (limpio.isEmpty()) return resultado

        for (coincidencia in regex.findAll(limpio)) {
            val fragmento = coincidencia.groupValues[1].trim()
            if (fragmento.isEmpty()) continue
            val signo = coincidencia.groupValues[2]
            val pausa = when (signo) {
                ".", "!", "?" -> config.punto
                "\n" -> config.saltoDeLinea
                ";" -> config.puntoYComa
                ":" -> config.dosPuntos
                "," -> config.coma
                "\"" -> config.comillas
                else -> config.finSinPuntuacion
            }
            resultado.add(Fragmento(fragmento, pausa))
        }
        return resultado
    }
}
