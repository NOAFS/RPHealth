package io.github.noafs.andanza.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private fun at(day: Long) = day0.plusDays(day).atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun game(hero: String = "tinta") = engine.newGame(hero, at(0), seed = 7)
    private fun book(read: Double, id: String = "1", started: Long? = -30, finished: Long? = null, pages: Int = 400) =
        BookRead(id, "libro$id", "Título $id", pages, read, started?.let { day0.plusDays(it).toString() }, finished?.let { day0.plusDays(it).toString() })

    private fun GameState.read(day: Long, vararg books: BookRead) = engine.creditReading(engine.advance(this, at(day)), books.toList(), at(day))

    @Test
    fun `lo leido antes de conectar no cuenta`() {
        val s = game().read(0, book(200.0), book(300.0, "2", finished = -5))
        assertEquals(0.0, s.library.pages, 0.0)
        assertTrue(s.library.books.isEmpty())
        val again = s.read(1, book(200.0), book(300.0, "2", finished = -5), book(90.0, "3", started = -10))
        assertEquals("ni un libro viejo que aparece después", 0.0, again.library.pages, 0.0)
    }

    @Test
    fun `las paginas nuevas ensenan hechizos y entrenan la zona`() {
        val s = game().read(0, book(200.0))
        val after = s.read(1, book(230.0))
        assertEquals(30.0, after.library.pages, 1e-9)
        assertEquals(listOf("ascua"), engine.spells.known(after).map { it.id })
        assertTrue(after.regions.getValue("arcanista").points >= 30 * 3.5)
        assertTrue(after.chronicle.any { it.kind == EventKind.SPELL && "Ascua" in it.text })
        val same = after.read(1, book(230.0))
        assertEquals("repetir no suma", after.library.pages, same.library.pages, 0.0)
        assertEquals(after.regions, same.regions)
        assertEquals("corregir hacia atrás no quita ni repite", 30.0, after.read(2, book(210.0)).read(3, book(230.0)).library.pages, 1e-9)
    }

    @Test
    fun `varios dias sin conexion se reparten`() {
        val s = game().read(0, book(0.0)).read(4, book(100.0))
        val pages = (1L..4L).map { s.days.getValue(day0.plusDays(it).toString()).metrics[Metric.READING_PAGES] }
        assertEquals(listOf<Double?>(25.0, 25.0, 25.0, 25.0), pages)
    }

    @Test
    fun `apuntar mil paginas de golpe tiene tope`() {
        val s = game().read(0).read(1, book(1000.0, started = 1))
        assertEquals(engine.content.rules.pagesPerDayCap, s.library.pages, 1e-9)
    }

    @Test
    fun `terminar un libro da un unico hechizo con su nombre`() {
        val s = game().read(0, book(200.0)).read(2, book(200.0, finished = 2))
        assertEquals(200.0, s.library.pages, 1e-9)
        assertEquals("Título 1", s.library.books.single().title)
        assertTrue(engine.spells.known(s).any { it.name == "Eco de «Título 1»" })
        val reread = s.read(9, book(400.0, finished = 2), book(400.0, started = 3, finished = 9).copy(id = "otra"))
        assertEquals("releer cuenta páginas pero no repite hechizo", 1, reread.library.books.size)
        assertEquals(600.0, reread.library.pages, 1e-9)
    }

    @Test
    fun `los hechizos elegidos van primero y no pasan del limite`() {
        var s = game().let { it.copy(library = it.library.copy(pages = 850.0)) }
        assertEquals(2, engine.spells.active(s).map { it.effect }.toSet().size)
        for (spell in engine.spells.known(s)) s = engine.toggleSpell(s, spell.id)
        assertEquals(listOf("ascua", "aliento"), engine.spells.active(s).map { it.id })
        s = engine.toggleSpell(s, "ascua")
        assertEquals("aliento", engine.spells.active(s).first().id)
        assertEquals(2, engine.spells.active(s).size)
    }

    @Test
    fun `cada hechizo ayuda en combate`() {
        val hero = Fighter("h", 100.0, 20.0, 10.0)
        val monster = Fighter("m", 170.0, 14.0, 10.0)
        fun wins(spells: List<Spell>) = Rng(5).let { rng -> (1..2000).count { Combat.fight(hero.copy(spells = spells), 100.0, monster, rng).won } }
        val none = wins(emptyList())
        for (spell in engine.content.spells) assertTrue("${spell.name}: ${wins(listOf(spell))} > $none", wins(listOf(spell)) > none)
    }

    @Test
    fun `desconectar conserva lo aprendido`() {
        val s = engine.disconnectReading(game().read(0, book(0.0)).read(1, book(400.0, finished = 1)))
        assertEquals(1, s.library.books.size)
        val back = s.read(20, book(50.0, "9", started = 10))
        assertEquals(s.library.pages, back.library.pages, 0.0)
    }
}
