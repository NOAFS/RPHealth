package io.github.noafs.rphealth.core

import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UrdimbreTest {
    /** El ejemplo del contrato, con un campo de más. */
    private val example = """
        {"format":"urdimbre game days 1","today":"2026-03-05","new":[1],
         "levels":[{"id":"essential","name":"Essential"},{"id":"important","name":"Important"},{"id":"improvement","name":"Optional"}],
         "days":[
          {"day":"2026-03-04","complete":true,"resting":false,"updated":"2026-03-05T07:12:44.120Z","counts":{
            "essential":{"planned":4,"done":3},"important":{"planned":2,"done":2},"improvement":{"planned":0,"done":0}}},
          {"day":"2026-03-05","complete":false,"resting":true,"updated":"2026-03-05T18:40:02Z","counts":{
            "essential":{"planned":4,"done":1},"important":{"planned":1,"done":0},"improvement":{"planned":1,"done":1}}}]}
    """.trimIndent()

    @Test
    fun `lee el ejemplo del contrato`() {
        val (first, second) = Urdimbre.readDays(example)
        assertEquals("2026-03-04", first.date)
        assertEquals(TaskLevel("essential", "Essential", due = 4, done = 3), first.levels[0])
        assertEquals("Optional", first.levels[2].name)
        assertEquals(true, second.rest)
        assertEquals(1_772_736_002_000, second.updatedAt)
    }

    @Test
    fun `lee las etiquetas si vienen`() {
        val text = """{"format":"urdimbre game days 1","levels":[{"id":"essential","name":"Esencial"}],"tags":[{"id":"t1","name":"Meditar"},{"id":"t2","name":"Leer"}],
            "days":[{"day":"2026-03-04","counts":{},"tagCounts":{"t1":{"planned":2,"done":1},"otra":{"planned":1,"done":1}}},{"day":"2026-03-05","counts":{}}]}"""
        val (first, second) = Urdimbre.readDays(text)
        assertEquals(listOf(TaskTag("t1", "Meditar", 2, 1)), first.tags)
        assertEquals(emptyList<TaskTag>(), second.tags)
        assertEquals("sin etiquetas también vale", emptyList<TaskTag>(), Urdimbre.readDays(example)[0].tags)
    }

    @Test
    fun `rechaza lo que no cumple el contrato`() {
        listOf("", "{}", example.replace("days 1", "days 2"), example.replace("\"done\":3", "\"done\":9"), example.replace("\"2026-03-04\"", "\"ayer\"")).forEach {
            assertThrows(IllegalArgumentException::class.java) { Urdimbre.readDays(it) }
        }
    }

    @Test
    fun `escribe el estado con el formato del contrato`() {
        val engine = Engine(zoneId = ZoneOffset.UTC)
        val s = engine.newGame("zarza", 1_772_736_060_000, seed = 1, name = "Zarza").copy(village = Village(levels = mapOf("huerto" to 2, "fragua" to 1)))
        assertEquals(
            """{"format":"urdimbre game state 1","updated":"2026-03-05T18:41:00Z","hero":{"name":"Zarza","level":1,"progress":0.0},"village":{"level":3,"buildings":2}}""",
            Urdimbre.writeState(engine, s),
        )
    }

    @Test
    fun `los niveles de serie se leen en el idioma del juego y los puestos a mano, tal cual`() {
        fun name(id: String, name: String, l: Language) = Urdimbre.nameOf(TaskLevel(id, name, 1, 0), l)
        assertEquals("Esencial", name("essential", "Essential", Language.ES))
        assertEquals("Important", name("important", "Importante", Language.EN))
        assertEquals("Mejora", name("improvement", "Improvement", Language.ES))
        assertEquals("Optional", name("improvement", "Opcional", Language.EN))
        assertEquals("Algún día", name("improvement", "Algún día", Language.EN))
        assertEquals("Important", name("essential", "Important", Language.ES))
        assertEquals("Extra", name("otro", "Extra", Language.ES))
    }
}
