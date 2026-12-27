package io.github.noafs.andanza.data

import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.LevelRule
import io.github.noafs.andanza.core.TaskLevel
import java.time.LocalDate

/**
 * De dónde salen las tareas del día. Hoy solo existe [SampleTasks]; la conexión con Urdimbre será otra
 * implementación de esta interfaz cuando su contrato esté escrito, sin cambios en el resto del juego.
 */
interface TaskSource {
    suspend fun read(from: LocalDate, to: LocalDate): List<DayTasks>
}

/** Tareas de prueba que se marcan a mano dentro del juego. Se guardan con la partida. */
class SampleTasks(private val load: () -> List<DayTasks>) : TaskSource {
    override suspend fun read(from: LocalDate, to: LocalDate): List<DayTasks> =
        load().filter { LocalDate.parse(it.date) in from..to }

    companion object {
        val defaultRules = mapOf(
            "esencial" to LevelRule(growth = 6, required = true),
            "importante" to LevelRule(growth = 3, required = false),
            "opcional" to LevelRule(growth = 1, required = false),
        )

        fun emptyDay(date: String) = DayTasks(
            date,
            listOf(TaskLevel("esencial", "Esencial", 3, 0), TaskLevel("importante", "Importante", 2, 0), TaskLevel("opcional", "Opcional", 2, 0)),
        )
    }
}
