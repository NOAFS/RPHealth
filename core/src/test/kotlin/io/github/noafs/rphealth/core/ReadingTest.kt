package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private fun at(day: Long) = day0.plusDays(day).atTime(20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun game(hero: String = "tinta") = engine.newGame(hero, at(0), seed = 7)
    private fun book(read: Double, id: String = "1", started: Long? = -30, finished: Long? = null, pages: Int = 400) =
        BookRead(id, "libro$id", "Título $id", pages, read, started?.let { day0.plusDays(it).toString() }, finished?.let { day0.plusDays(it).toString() })

    private fun taught(spell: String) = engine.content.spells.first { it.id == spell }.let { BookSpell(spell, spell, day0.toString(), it.effect, it.value, spell) }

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
        assertTrue(s.chronicle.any { it.kind == EventKind.SPELL && "Has leído «Título 1»" in it.text && "Ascua" in it.text })
        assertEquals(200.0, s.library.pages, 1e-9)
        assertEquals("Título 1", s.library.books.single().title)
        val reread = s.read(9, book(400.0, finished = 2), book(400.0, started = 3, finished = 9).copy(id = "otra"))
        assertEquals("releer cuenta páginas pero no repite hechizo", 1, reread.library.books.size)
        assertEquals(600.0, reread.library.pages, 1e-9)
    }

    @Test
    fun `cuando no quedan hechizos comunes el libro da uno propio`() {
        val all = engine.content.spells.map { it.id }
        val s = game().let { it.copy(library = it.library.copy(books = all.map(::taught))) }.read(0).read(1, book(400.0, started = 1, finished = 1))
        assertEquals("sin hechizos comunes, prefiere una técnica", listOf("tinta-1"), engine.spells.techniques(s).map { it.id })
        assertEquals("Eco de «Título 1»", engine.spells.known(engine.studyBook(s, "libro1", technique = false)).last().name)
        assertEquals(null, engine.spells.next(s))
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
        var s = game().let { it.copy(library = it.library.copy(books = listOf(taught("ascua"), taught("aliento")))) }
        assertEquals(2, engine.spells.active(s).map { it.effect }.toSet().size)
        for (spell in engine.spells.known(s)) s = engine.toggleSpell(s, spell.id)
        assertEquals(listOf("ascua", "aliento"), engine.spells.active(s).map { it.id })
        s = s.copy(library = s.library.copy(books = s.library.books + taught("savia")))
        assertEquals("con tres libros cabe otro", 3, engine.spells.slots(s))
        s = s.copy(library = s.library.copy(books = s.library.books - taught("savia")))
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
        assertTrue("Movimiento de conclusión" in s.chronicle.last { it.kind == EventKind.SPELL }.text)
        assertEquals("sale a media barra", listOf("filo-1"), engine.heroFighter(s).halfway.map { it.id })
        assertEquals(listOf("filo"), engine.heroFighter(s).skills.map { it.id })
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

    private fun GameState.byHand() = copy(library = library.copy(byHand = true))

    @Test
    fun `un libro apuntado a mano ensena como los demas`() {
        val s = game().byHand()
        val one = engine.addBook(s, " Dune ", 700, at(0))
        assertEquals(listOf("ascua"), engine.spells.known(one).map { it.id })
        assertTrue(one.chronicle.any { it.kind == EventKind.SPELL && "Has leído «Dune»" in it.text })
        assertTrue(EventKind.SPELL in one.days.getValue(day0.toString()).marks)
        assertEquals("sin activarlo no se puede", game(), engine.addBook(game(), "Dune", 700, at(0)))
    }

    @Test
    fun `a mano se apunta un libro cada tres dias`() {
        val one = engine.addBook(game().byHand(), "Uno", 100, at(0))
        assertEquals(day0.plusDays(3), engine.nextByHand(one, at(2)))
        assertEquals(1, engine.addBook(one, "Dos", 100, at(2)).library.books.size)
        assertEquals(2, engine.addBook(one, "Dos", 100, at(3)).library.books.size)
        assertEquals("el mismo no vale dos veces", 1, engine.addBook(one, "¡UNO!", 100, at(3)).library.books.size)
    }

    @Test
    fun `borrar un libro a mano se lleva lo que enseno`() {
        val s = game().byHand()
        val one = engine.addBook(s, "Uno", 100, at(0)).let { engine.toggleSpell(it, "ascua") }
        val gone = engine.removeBook(one, one.library.books.single().bookId)
        assertEquals(s.library, gone.library)
        assertEquals("y se puede apuntar el bueno", 1, engine.addBook(gone, "Dos", 100, at(0)).library.books.size)
        val real = game().read(0).read(2, book(200.0, started = 1, finished = 2))
        assertEquals("los de Hardcover no se borran", real.library, engine.removeBook(real, real.library.books.single().bookId).library)
    }

    @Test
    fun `el mismo libro por Hardcover y a mano cuenta una vez`() {
        val s = engine.addBook(game().byHand().read(0), "titulo 1", 400, at(0)).read(2, book(400.0, started = 1, finished = 2))
        assertEquals(1, s.library.books.size)
        val other = game().byHand().read(0).read(2, book(400.0, started = 1, finished = 2))
        assertEquals(1, engine.addBook(other, "Título 1", 400, at(2)).library.books.size)
    }

    @Test
    fun `hay lectura solo con alguna via o con libros`() {
        assertFalse(engine.hasReading(game()))
        assertTrue(engine.hasReading(game().byHand()))
        assertTrue(engine.hasReading(game().read(0)))
        val book = engine.addBook(game().byHand(), "Uno", 100, at(0))
        assertTrue("los libros se quedan", engine.hasReading(book.copy(library = book.library.copy(byHand = false))))
        val tasks = engine.connectTasks(game(), Urdimbre.defaultRules, at(0))
        fun tagged(name: String) = engine.creditTasks(tasks, listOf(DayTasks(day0.toString(), emptyList(), tags = listOf(TaskTag("t", name, 1, 0)))), at(0))
        assertTrue(engine.hasReading(tagged("Leer")))
        assertFalse(engine.hasReading(tagged("Correr")))
    }
}
