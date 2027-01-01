package io.github.noafs.rphealth.core

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Los dos mensajes del contrato con Urdimbre (docs/game.md en NOAFS/gtd-app). Aquí solo se leen y se escriben.
 */
object Urdimbre {
    const val ESSENTIAL = "essential"
    const val IMPORTANT = "important"
    const val IMPROVEMENT = "improvement"

    val defaultRules = mapOf(
        ESSENTIAL to LevelRule(growth = 6, required = true),
        IMPORTANT to LevelRule(growth = 3, required = false),
        IMPROVEMENT to LevelRule(growth = 1, required = false),
    )

    /** Los que trae Urdimbre de serie, en español y en inglés. Llegan en el idioma de Urdimbre. */
    private val ownNames = mapOf(ESSENTIAL to listOf("Esencial" to "Essential"), IMPORTANT to listOf("Importante" to "Important"), IMPROVEMENT to listOf("Mejora" to "Improvement", "Opcional" to "Optional"))

    /** El nombre de [level] en el idioma del juego. Si se lo ha puesto la persona, tal cual. */
    fun nameOf(level: TaskLevel, language: Language): String {
        val name = level.name.trim()
        val (es, en) = ownNames[level.id].orEmpty().firstOrNull { (es, en) -> name.equals(es, ignoreCase = true) || name.equals(en, ignoreCase = true) } ?: return level.name
        return language(es, en)
    }

    private const val DAYS_FORMAT = "urdimbre game days 1"
    private const val STATE_FORMAT = "urdimbre game state 1"

    // Pueden aparecer campos nuevos sin avisar.
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    /** Lanza [IllegalArgumentException] si no es lo que dice el contrato. */
    fun readDays(text: String): List<DayTasks> {
        val message = json.decodeFromString(Days.serializer(), text)
        require(message.format == DAYS_FORMAT) { "Formato desconocido" }
        return message.days.map { day ->
            require(runCatching { LocalDate.parse(day.day) }.isSuccess) { "Fecha mal escrita" }
            DayTasks(
                date = day.day,
                levels = message.levels.map { level ->
                    val count = day.counts[level.id] ?: Count()
                    require(count.planned >= 0 && count.done in 0..count.planned) { "Recuento imposible" }
                    TaskLevel(level.id, level.name, due = count.planned, done = count.done)
                },
                tags = message.tags.mapNotNull { tag ->
                    val count = day.tagCounts[tag.id] ?: return@mapNotNull null
                    require(count.planned >= 0 && count.done in 0..count.planned) { "Recuento imposible" }
                    TaskTag(tag.id, tag.name, due = count.planned, done = count.done, minutes = count.minutes?.takeIf { it in 0.0..1440.0 })
                },
                blank = message.tags.map { it.id }.filter { it !in day.tagCounts }.toSet(),
                rest = day.resting,
                updatedAt = runCatching { Instant.parse(day.updated).toEpochMilli() }.getOrDefault(0),
            )
        }
    }

    /** Lo que el juego deja leer. Nada de esto viene de los datos de salud en sí. */
    fun writeState(engine: Engine, s: GameState): String {
        val levels = s.village.levels.values
        return json.encodeToString(
            State.serializer(),
            State(
                updated = Instant.ofEpochMilli(s.lastTick).toString(),
                hero = Hero(s.heroName, engine.heroLevel(s), engine.stats.progress(s)),
                village = Village(level = levels.sum(), buildings = levels.count { it > 0 }),
            ),
        )
    }

    @Serializable private data class Days(val format: String, val levels: List<Level>, val tags: List<Level> = emptyList(), val days: List<Day>)
    @Serializable private data class Level(val id: String, val name: String)
    @Serializable private data class Count(val planned: Int = 0, val done: Int = 0, val minutes: Double? = null)
    @Serializable private data class Day(val day: String, val resting: Boolean = false, val updated: String = "", val counts: Map<String, Count> = emptyMap(), val tagCounts: Map<String, Count> = emptyMap())
    @Serializable private data class State(val format: String = STATE_FORMAT, val updated: String, val hero: Hero, val village: Village)
    @Serializable private data class Hero(val name: String?, val level: Int, val progress: Double)
    @Serializable private data class Village(val level: Int, val buildings: Int)
}
