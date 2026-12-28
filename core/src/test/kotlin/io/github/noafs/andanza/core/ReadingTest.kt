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
    fun `las paginas nuevas se cuentan una vez y no suben stats`() {
        val s = game().read(0, book(200.0))
        val after = s.read(1, book(230.0))
        assertEquals(30.0, after.library.pages, 1e-9)
        assertTrue("unas páginas no bastan", engine.spells.known(after).isEmpty())
        assertEquals(s.attributePoints.values.sum(), after.attributePoints.values.sum(), 0.0)
        val same = after.read(1, book(230.0))
        assertEquals("repetir no suma", after.library.pages, same.library.pages, 0.0)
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
    fun `cada libro terminado ensena un hechizo a un mago`() {
        val s = game().read(0, book(200.0)).read(2, book(200.0, finished = 2))
        assertEquals(listOf("ascua"), engine.spells.known(s).map { it.id })
        assertTrue(s.chronicle.any { it.kind == EventKind.SPELL && "De «Título 1»" in it.text && "Ascua" in it.text })
        assertEquals(200.0, s.library.pages, 1e-9)
        assertEquals("Título 1", s.library.books.single().title)
        val reread = s.read(9, book(400.0, finished = 2), book(400.0, started = 3, finished = 9).copy(id = "otra"))
        assertEquals("releer cuenta páginas pero no repite hechizo", 1, reread.library.books.size)
        assertEquals(600.0, reread.library.pages, 1e-9)
    }

    @Test
    fun `cuando no quedan hechizos comunes el libro da uno propio`() {
        val all = engine.content.spells.map { it.id }
        val s = game().let { it.copy(library = it.library.copy(learned = all)) }.read(0).read(1, book(400.0, started = 1, finished = 1))
        assertEquals("sin hechizos comunes, prefiere una técnica", listOf("tinta-1"), engine.spells.techniques(s).map { it.id })
        assertEquals("Eco de «Título 1»", engine.spells.known(engine.studyBook(s, "libro1", technique = false)).last().name)
        assertEquals(null, engine.spells.next(s))
    }

    @Test
    fun `los hechizos aprendidos por paginas se conservan`() {
        val old = game().copy(version = 2).let { it.copy(library = it.library.copy(pages = 850.0, books = listOf(BookSpell("9", "Viejo", "2027-01-01", SpellEffect.HEAL, 0.1)))) }
        val s = engine.migrate(old)
        assertEquals(listOf("ascua", "aliento", "velo", "desgana", "centella", "savia", "libro-9"), engine.spells.known(s).map { it.id })
        assertEquals(s, engine.migrate(s))
        assertEquals("muralla", engine.spells.next(s)?.id)
    }

    @Test
    fun `sin biblioteca, las paginas de las etiquetas valen por libros sin titulo`() {
        fun day(n: Long, times: Int) = listOf(DayTasks(day0.plusDays(n).toString(), emptyList(), tags = listOf(TaskTag("l", "Leer", times, times))))
        var s = engine.connectTasks(game(), Urdimbre.defaultRules, at(0))
        for (n in 0L..2L) s = engine.creditTasks(engine.advance(s, at(n)), day(n, 12), at(n))
        assertEquals(360.0, s.library.pages, 1e-9)
        assertEquals(listOf("ascua"), engine.spells.known(s).map { it.id })
        assertEquals(60.0, s.library.loose, 1e-9)
    }

    @Test
    fun `se ve por donde va cada libro abierto`() {
        val s = game().read(0, book(120.0).copy(isReading = true), book(300.0, "2", finished = -5))
        assertEquals(listOf(OpenBook("Título 1", 120.0, 400)), s.library.open)
        assertTrue(engine.disconnectReading(s).library.open.isEmpty())
    }

    @Test
    fun `los hechizos elegidos van primero y no pasan del limite`() {
        var s = game().let { it.copy(library = it.library.copy(learned = listOf("ascua", "aliento"))) }
        assertEquals(2, engine.spells.active(s).map { it.effect }.toSet().size)
        for (spell in engine.spells.known(s)) s = engine.toggleSpell(s, spell.id)
        assertEquals(listOf("ascua", "aliento"), engine.spells.active(s).map { it.id })
        s = s.copy(library = s.library.copy(learned = s.library.learned + "savia"))
        assertEquals("con tres libros cabe otro", 3, engine.spells.slots(s))
        s = s.copy(library = s.library.copy(learned = s.library.learned - "savia"))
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
    fun `de cada libro se elige hechizo o tecnica, y se puede cambiar`() {
        val s = game("filo").read(0).read(1, book(400.0, started = 1, finished = 1))
        assertEquals("quien no es mago aprende una técnica", listOf("filo-1"), engine.spells.techniques(s).map { it.id })
        assertTrue(engine.spells.known(s).isEmpty())
        assertTrue("Finta" in s.chronicle.last { it.kind == EventKind.SPELL }.text)
        assertEquals(listOf("filo", "filo-1"), engine.heroFighter(s).skills.map { it.id })
        assertTrue("es de su clase", engine.spells.techniques(engine.chooseHero(s, "egida")).isEmpty())

        val spell = engine.studyBook(s, "libro1", technique = false)
        assertEquals(listOf("ascua"), engine.spells.known(spell).map { it.id })
        assertTrue(engine.spells.techniques(spell).isEmpty())
        assertEquals(s, engine.studyBook(spell, "libro1", technique = true))

        val many = s.copy(library = s.library.copy(books = List(8) { BookSpell("$it", "", "2027-01-01", SpellEffect.BOLT, 0.3, technique = "filo") }))
        assertEquals(3, engine.spells.techniques(many).size)
        assertTrue("los de más las mejoran", engine.spells.techniques(many).last().value > engine.content.hero("filo").techniques.last().value)
    }

    @Test
    fun `desconectar conserva lo aprendido`() {
        val s = engine.disconnectReading(game().read(0, book(0.0)).read(1, book(400.0, finished = 1)))
        assertEquals(1, s.library.books.size)
        val back = s.read(20, book(50.0, "9", started = 10))
        assertEquals(s.library.pages, back.library.pages, 0.0)
    }
}
