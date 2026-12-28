package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageTest {
    private val start = LocalDate.of(2026, 3, 2).atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val spanish = Regex("[áéíóúñÁÉÍÓÚÑ¿¡«»]|\\b(el|la|los|las|de|del|que|con|sin|una|unos|y|nivel)\\b", RegexOption.IGNORE_CASE)

    @Test
    fun `cada texto del contenido tiene su traducción y no sobra ninguna`() {
        val texts = Translation.texts(Json.parseToJsonElement(Translation.resource("/content.json"))).toSet()
        assertEquals("faltan", emptySet<String>(), texts - Translation.english.keys)
        assertEquals("sobran", emptySet<String>(), Translation.english.keys - texts)
        assertEquals(emptyList<String>(), Translation.english.values.filter { spanish.containsMatchIn(it) })
    }

    @Test
    fun `una partida entera en inglés no dice nada en español`() {
        val engine = Engine(Content.of(Language.EN), ZoneOffset.UTC)
        var s = engine.connectTasks(engine.newGame("zarza", start, seed = 5, name = "Ana"), Urdimbre.defaultRules, start)
        val told = mutableSetOf<Event>()
        for (day in 0L..120L) {
            val date = LocalDate.of(2026, 3, 2).plusDays(day).toString()
            val health = DayHealth(date, mapOf(Metric.STEPS to 14_000.0, Metric.SLEEP_MIN to 470.0, Metric.CARDIO_MIN to 40.0, Metric.READING_PAGES to 40.0))
            val tasks = DayTasks(date, listOf(TaskLevel("essential", "Essential", 3, 3)), tags = listOf(TaskTag("g", "Guitar", 1, 1), TaskTag("m", "Meditate", 1, 1)))
            s = engine.catchUp(s, listOf(health), listOf(tasks), start + (day + 1) * 86_400_000 - 36_000_000)
            told += s.chronicle
        }
        assertEquals("las etiquetas en inglés también encuentran su oficio", setOf("musica", "meditacion"), s.crafts.keys)
        assertTrue("se ha visto casi todo: ${told.map { it.kind }.toSet()}", told.map { it.kind }.toSet().size >= 14)
        assertEquals(emptyList<String>(), told.map { it.text }.filter { spanish.containsMatchIn(it) })
    }

    @Test
    fun `cambiar de idioma no cambia la partida`() {
        val es = Engine(Content.of(Language.ES), ZoneOffset.UTC)
        val en = Engine(Content.of(Language.EN), ZoneOffset.UTC)
        val later = start + 5 * 86_400_000L
        val a = es.catchUp(es.newGame("roble", start, seed = 3), emptyList(), emptyList(), later)
        val b = en.catchUp(en.newGame("roble", start, seed = 3), emptyList(), emptyList(), later)
        assertEquals(a.copy(chronicle = emptyList()), b.copy(chronicle = emptyList()))
    }

    @Test
    fun `los nombres los pone la persona`() {
        val engine = Engine(zoneId = ZoneOffset.UTC)
        val s = engine.newGame("zarza", start, seed = 1, name = "  Ana\n María  ")
        assertEquals("Ana María", engine.heroName(s))
        assertTrue(s.chronicle.first().text.startsWith("Ana María se pone en camino."))
        assertEquals("vacío no vale", "Ana María", engine.heroName(engine.nameHero(s, "  ")))
        assertEquals(Engine.MAX_NAME, engine.heroName(engine.nameHero(s, "x".repeat(90))).length)

        val old = engine.newGame("zarza", start, seed = 1)
        assertNull("las partidas de antes no tienen nombre", old.heroName)
        assertEquals("Sombra", engine.heroName(old))

        val ally = engine.content.allies.first()
        val renamed = engine.rename(s, ally.id, "Marta")
        assertEquals("Marta", engine.allyName(renamed, ally))
        assertEquals(ally.name, engine.allyName(engine.rename(renamed, ally.id, ""), ally))
    }
}
