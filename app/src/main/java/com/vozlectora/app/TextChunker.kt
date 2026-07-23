package com.vozlectora.app

/**
 * Divide un texto largo en fragmentos cortos (mejor para el motor de síntesis)
 * y calcula la pausa de silencio que debe ir después de cada uno, según el
 * signo de puntuación que lo separa del siguiente fragmento.
 */
object TextChunker {

    data class Fragmento(val texto: String, val pausaMs: Int)

    private val regex = Regex("([^.!?;:,\\n]+)([.!?;:,\\n]|$)")

    fun dividir(texto: String): List<Fragmento> {
        val resultado = mutableListOf<Fragmento>()
        val limpio = texto.replace("\r\n", "\n").trim()
        if (limpio.isEmpty()) return resultado

        for (coincidencia in regex.findAll(limpio)) {
            val fragmento = coincidencia.groupValues[1].trim()
            if (fragmento.isEmpty()) continue
            val signo = coincidencia.groupValues[2]
            val pausa = when (signo) {
                ".", "!", "?" -> 450
                "\n" -> 550
                ";", ":" -> 320
                "," -> 180
                else -> 300 // fin de texto sin puntuación
            }
            resultado.add(Fragmento(fragmento, pausa))
        }
        return resultado
    }
}
