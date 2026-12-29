package io.github.noafs.rphealth.data

import io.github.noafs.rphealth.tr
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.TaskLevel
import io.github.noafs.rphealth.core.TaskTag
import io.github.noafs.rphealth.core.Urdimbre
import io.github.noafs.rphealth.link.Reading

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
