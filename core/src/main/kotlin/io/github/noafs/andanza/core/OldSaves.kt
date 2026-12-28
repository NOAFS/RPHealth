package io.github.noafs.andanza.core

import kotlin.math.pow
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Lee las partidas de antes de la 0.14.0, que tenían otras clases, otras stats y el nivel sacado de ellas. Es el único sitio que
 * sabe cómo se llamaban. Cuando no quede ninguna, se borra este archivo.
 */
object OldSaves : JsonTransformingSerializer<GameState>(GameState.serializer()) {
    private const val FIRST_NEW = 6
    private val zones = mapOf("guardian" to "paladin", "cazador" to "arquero", "nigromante" to "umbrio")
    private val renamed = zones + mapOf("roble" to "egida", "trocha" to "tejo", "STRENGTH_MIN" to "EXERCISE_MIN", "CARDIO_MIN" to "RUN_MIN", "upkeepEnergy" to "energy")
    private val gone = setOf("FLOORS", "VARIETY", "STREAK")
    private val talent = Regex("(${zones.keys.joinToString("|")})-(\\d)")

    /** Textos de la persona o ya escritos, que se quedan como están. */
    private val texts = setOf("heroName", "names", "chronicle", "library")

    override fun transformDeserialize(element: JsonElement): JsonElement {
        val old = element.jsonObject
        if ((old["version"]?.jsonPrimitive?.intOrNull ?: 1) >= FIRST_NEW) return element
        val points = old["attributePoints"]?.jsonObject.orEmpty().mapValues { it.value.jsonPrimitive.doubleOrNull ?: 0.0 }
        fun of(name: String) = points[name] ?: 0.0
        // El vigor desaparece: lo que daba lo da ahora el nivel, y lo entrenado se reparte entre las tres.
        val shared = of("VIGOR") / 3
        val kept = JsonObject(old.filterKeys { it != "attributePoints" }.mapValues { (k, v) -> if (k in texts) v else if (k == "days") JsonObject(v.jsonObject.mapValues { (_, d) -> day(d) }) else rename(v) })
        return JsonObject(
            kept + mapOf(
                "attributePoints" to JsonObject(mapOf("FUERZA" to of("FUERZA"), "AGILIDAD" to of("DESTREZA"), "INTELIGENCIA" to of("TEMPLE")).mapValues { JsonPrimitive(it.value + shared) }),
                "xp" to JsonPrimitive(experience(points.values)),
            ),
        )
    }

    /** Lo ya abonado de un día se vuelve a contar con las medidas nuevas en [Engine.migrate]. */
    private fun day(d: JsonElement) = rename(JsonObject(d.jsonObject - "attributePoints"))

    /** La que hace falta para seguir en el nivel que tenía. */
    private fun experience(points: Collection<Double>): Double {
        val level = 1 + points.sumOf { ((it / 30).pow(1 / 1.5) + 1e-9).toInt() } / 2
        return Stats(Content.default).xpFor(level)
    }

    private fun rename(e: JsonElement): JsonElement = when (e) {
        is JsonObject -> JsonObject(e.filterKeys { it !in gone }.entries.associate { (k, v) -> rename(k) to rename(v) })
        is JsonArray -> JsonArray(e.map(::rename))
        is JsonPrimitive -> if (e.isString) JsonPrimitive(rename(e.content)) else e
    }

    private fun rename(s: String): String = renamed[s] ?: talent.matchEntire(s)?.destructured?.let { (zone, n) -> "${zones.getValue(zone)}-$n" } ?: s
}
