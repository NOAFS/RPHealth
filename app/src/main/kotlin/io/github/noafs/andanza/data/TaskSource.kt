package io.github.noafs.andanza.data

import io.github.noafs.andanza.tr
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.TaskLevel
import io.github.noafs.andanza.core.TaskTag
import io.github.noafs.andanza.core.Urdimbre
import io.github.noafs.andanza.link.Reading

/** De dónde salen las tareas. En la app es Urdimbre; en las pruebas, cualquier otra cosa. */
fun interface TaskSource {
    suspend fun read(): Reading
}

/** Un día vacío para las tareas a mano de la versión de pruebas. Usa los mismos niveles que Urdimbre. */
fun emptySampleDay(date: String) = DayTasks(
    date,
    listOf(
        TaskLevel(Urdimbre.ESSENTIAL, tr("Esencial", "Essential"), 3, 0),
        TaskLevel(Urdimbre.IMPORTANT, tr("Importante", "Important"), 2, 0),
        TaskLevel(Urdimbre.IMPROVEMENT, tr("Opcional", "Optional"), 2, 0),
    ),
    tags = listOf(TaskTag("meditar", tr("Meditar", "Meditate"), 2, 0), TaskTag("leer", tr("Leer", "Read"), 2, 0), TaskTag("guitarra", tr("Guitarra", "Guitar"), 2, 0)),
)
