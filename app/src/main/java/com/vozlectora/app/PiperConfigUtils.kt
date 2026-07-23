package com.vozlectora.app

import org.json.JSONObject
import org.yaml.snakeyaml.Yaml
import java.io.File

object PiperConfigUtils {

    /**
     * Las voces Piper "crudas" (.onnx + su config .onnx.json o .yaml) no traen
     * tokens.txt, que es lo que necesita el motor de síntesis. Esta función lo
     * genera a partir del "phoneme_id_map" de la config, si hace falta.
     */
    fun asegurarTokens(dir: File) {
        val yaTiene = dir.walkTopDown().any { it.name == "tokens.txt" }
        if (yaTiene) return

        val configJson = dir.walkTopDown().firstOrNull {
            it.name.endsWith(".onnx.json") || it.name.endsWith(".json")
        }
        val configYaml = dir.walkTopDown().firstOrNull {
            it.name.endsWith(".yaml") || it.name.endsWith(".yml")
        }

        val phonemeMap: Map<String, Int> = when {
            configJson != null -> leerDesdeJson(configJson) ?: return
            configYaml != null -> leerDesdeYaml(configYaml) ?: return
            else -> return
        }
        if (phonemeMap.isEmpty()) return

        File(dir, "tokens.txt").bufferedWriter().use { writer ->
            phonemeMap.entries.sortedBy { it.value }.forEach { (simbolo, id) ->
                writer.write("$simbolo $id")
                writer.newLine()
            }
        }
    }

    private fun leerDesdeJson(archivo: File): Map<String, Int>? {
        val json = JSONObject(archivo.readText())
        val mapa = json.optJSONObject("phoneme_id_map") ?: return null
        val resultado = mutableMapOf<String, Int>()
        mapa.keys().forEach { clave ->
            resultado[clave] = mapa.getJSONArray(clave).getInt(0)
        }
        return resultado
    }

    @Suppress("UNCHECKED_CAST")
    private fun leerDesdeYaml(archivo: File): Map<String, Int>? {
        val datos = Yaml().load<Map<String, Any?>>(archivo.readText()) ?: return null
        val mapa = datos["phoneme_id_map"] as? Map<String, Any?> ?: return null
        val resultado = mutableMapOf<String, Int>()
        mapa.forEach { (clave, valor) ->
            val id = when (valor) {
                is List<*> -> (valor.firstOrNull() as? Number)?.toInt()
                is Number -> valor.toInt()
                else -> null
            }
            if (id != null) resultado[clave] = id
        }
        return resultado
    }
}
