package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelicsTest {
    private val engine = Engine(zoneId = ZoneOffset.UTC)
    private val day0 = LocalDate.of(2027, 1, 10)
    private val start = day0.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val hour = 3_600_000L
    private fun game() = engine.newGame("egida", start, seed = 7).copy(energy = 0.0, provisions = 0.0)
    private fun boots(aura: Aura, level: Int = 20) = Item(Slot.BOTAS, 0, level, aura = aura)

    @Test
    fun `identifica solo y se pone lo que merece la pena`() {
        val s = game().copy(unknown = listOf(boots(Aura.BLESSED)))
        assertEquals("mientras no se sepa, no se lo pone", null, engine.advance(s, start + hour / 2).gear[Slot.BOTAS])
        val after = engine.advance(s, start + 5 * hour)
        assertEquals(boots(Aura.BLESSED), after.gear[Slot.BOTAS])
        assertTrue(after.unknown.isEmpty() && after.appraisal.practice > 0)
        assertTrue(after.chronicle.any { it.kind == EventKind.RELIC && "con bendición" in it.text })
    }

    @Test
    fun `lo maldito a veces se pega y a veces se deshace a tiempo`() {
        fun stuck(practice: Double) = (1L..300L).count { seed ->
            val s = game().copy(rng = seed, unknown = listOf(boots(Aura.CURSED)), gear = mapOf(Slot.BOTAS to boots(Aura.NORMAL, 30)), appraisal = Appraisal(practice = practice))
            val after = engine.advance(s, start + 5 * hour)
            val boots = after.gear.getValue(Slot.BOTAS)
            if (boots.aura == Aura.CURSED) assertEquals("no pierde lo que llevaba", boots(Aura.NORMAL, 30), boots.covers) else assertTrue(after.iron > 0)
            boots.aura == Aura.CURSED
        }
        assertTrue("${stuck(0.0)}", stuck(0.0) in 195..255)
        assertTrue("con práctica, menos: ${stuck(300.0)}", stuck(300.0) in 45..105)
    }

    @Test
    fun `cada maldicion se nota en algo`() {
        val clean = game().copy(gear = mapOf(Slot.BOTAS to boots(Aura.NORMAL)))
        val seen = (20..25).map { level ->
            val s = clean.copy(gear = mapOf(Slot.BOTAS to boots(Aura.CURSED, level)))
            val curse = engine.relics.curses(s).single()
            val a = engine.heroFighter(clean)
            val b = engine.heroFighter(s)
            assertTrue(
                "$curse",
                b.bleed > 0 || b.healing < 1 || b.brittle > 1 || b.clumsy > 1 || engine.energyPerFight(s) > engine.energyPerFight(clean) || engine.multiplier(s, Stat.GOLD) < engine.multiplier(clean, Stat.GOLD),
            )
            assertEquals(0.0, a.bleed, 0.0)
            curse
        }
        assertEquals(Curse.entries.toSet(), seen.toSet())
    }

    @Test
    fun `arriesgarse puede salir mal un tiempo y el altar lo acorta`() {
        val s = engine.wearUnknown(game().copy(unknown = listOf(boots(Aura.CURSED), boots(Aura.BLESSED, 40))), 0, start)
        assertEquals(Aura.CURSED, s.gear.getValue(Slot.BOTAS).aura)
        assertEquals("no se lo puede quitar", s, engine.wearUnknown(s, 0, start))
        fun daysCursed(from: GameState): Int {
            var x = from
            return (1..30).first { d -> x = engine.advance(x, start + d * 24 * hour); x.gear.getValue(Slot.BOTAS).aura != Aura.CURSED }
        }
        val low = daysCursed(s.copy(village = Village(levels = mapOf("altar" to 1))))
        val high = daysCursed(s.copy(village = Village(levels = mapOf("altar" to 2))))
        assertTrue("$low", low in 9..11)
        assertTrue("$high", high in 6..8)
        assertEquals("sin altar no se va", Aura.CURSED, engine.advance(s, start + 40 * 24 * hour).gear.getValue(Slot.BOTAS).aura)
        assertEquals("y el altar pasa a ser lo primero", "altar", engine.nextBuilding(s)?.id)
        val old = s.copy(gear = mapOf(Slot.BOTAS to s.gear.getValue(Slot.BOTAS).copy(covers = boots(Aura.NORMAL, 50))), village = Village(levels = mapOf("altar" to 1)))
        assertEquals("recupera lo de antes si era mejor", boots(Aura.NORMAL, 50), engine.advance(old, start + 13 * 24 * hour).gear[Slot.BOTAS])
    }

    @Test
    fun `sin leer cuesta identificar y cada libro lo hace mas facil para siempre`() {
        val s = game().copy(unknown = listOf(boots(Aura.NORMAL).copy(rarity = 4)))
        fun read(n: Int) = s.copy(library = s.library.copy(books = List(n) { BookSpell("$it", "", "2027-01-01", SpellEffect.BOLT, 0.3) }))
        fun days(x: GameState) = (1..60).first { d -> engine.advance(x, start + d * 24 * hour).unknown.isEmpty() }
        assertTrue("${days(s)}", days(s) in 3..8)
        assertTrue("${days(read(6))}", days(read(6)) * 2 <= days(s))
        assertTrue(engine.relics.sticks(read(6)) < engine.relics.sticks(s))
        val rested = engine.creditHealth(s, listOf(DayHealth(day0.toString(), mapOf(Metric.SLEEP_MIN to 480.0, Metric.READING_PAGES to 30.0))), start)
        assertEquals("dormir o empezar un libro no cuenta", s.appraisal, rested.appraisal)
    }

    @Test
    fun `el botin trae cosas sin identificar y la bolsa no se desborda`() {
        var s = engine.newGame("yunque", start, seed = 3)
        var seen = 0
        for (d in 0 until 20L) {
            val at = start + d * 24 * hour
            s = engine.catchUp(s, listOf(DayHealth(day0.plusDays(d).toString(), mapOf(Metric.STEPS to 9000.0, Metric.SLEEP_MIN to 440.0))), emptyList(), at)
            seen = maxOf(seen, s.unknown.size)
        }
        assertTrue("$seen", seen in 1..engine.content.rules.unknownMax)
        assertTrue(s.appraisal.practice > 5)
    }

    // ---------- Etiquetas y oficios ----------

    private fun tasks(vararg tags: TaskTag, back: Long = 0) = listOf(DayTasks(day0.minusDays(back).toString(), listOf(TaskLevel("essential", "Esencial", 1, 0)), tags = tags.toList()))
    private fun connected() = engine.connectTasks(game(), Urdimbre.defaultRules, start)

    @Test
    fun `meditar y leer entran solos por el nombre de la etiqueta`() {
        val s = engine.creditTasks(connected(), tasks(TaskTag("a", "Meditar", 2, 2), TaskTag("b", "Leer un rato", 1, 1)), start)
        val metrics = s.days.getValue(day0.toString()).metrics
        assertEquals(20.0, metrics[Metric.CALM_MIN])
        assertEquals(10.0, metrics[Metric.READING_PAGES])
        assertEquals(10.0, s.library.pages, 1e-9)
        assertTrue((s.attributePoints[Attribute.INTELIGENCIA] ?: 0.0) >= 60)
        assertEquals("el poblado no crece sin lo imprescindible", 0.0, s.village.growth, 0.0)
        assertEquals("repetir no suma", s, engine.creditTasks(s, tasks(TaskTag("a", "Meditar", 2, 2), TaskTag("b", "Leer un rato", 1, 1)), start))
    }

    @Test
    fun `las etiquetas se reconocen en los dos idiomas y como se escriban`() {
        fun craft(name: String) = engine.tagRule(connected(), TaskTag("t", name, 1, 1)).craft
        val names = mapOf(
            "meditacion" to listOf("Meditar", "#meditar", "salud/meditación", "MEDITACION", "🧘 Meditation", "Meditate", "mindfulness", "salud:relajación"),
            "lectura" to listOf("lectura", "@Leer", "Reading", "Books"),
            "musica" to listOf("musica", "Música", "Music", "tocar-guitarra", "Sing"),
            "cocina" to listOf("Cocinar", "Cooking"), "idiomas" to listOf("Inglés", "languages", "Japonés"),
            "dibujo" to listOf("Dibujar", "Drawing"), "manualidades" to listOf("cerámica", "Knitting"), "estudio" to listOf("Estudiar", "Study", "Studies"),
        )
        for ((id, list) in names) for (name in list) assertEquals(name, id, craft(name))
        for (name in listOf("Casa", "Work", "", "#", "123")) assertEquals(name, null, craft(name))
    }

    @Test
    fun `una etiqueta sin oficio lo encuentra al cambiar de nombre`() {
        val s = engine.creditTasks(connected(), tasks(TaskTag("a", "Cosas", 1, 1)), start)
        assertEquals(emptyMap<String, Double>(), s.crafts)
        assertEquals(1.0, engine.creditTasks(s, tasks(TaskTag("a", "Calma", 1, 1)), start).crafts["meditacion"])
        val none = engine.changeTagRule(s, "a", TagRule(null), start)
        assertEquals("si la persona dice que ninguno, ninguno", emptyMap<String, Double>(), engine.creditTasks(none, tasks(TaskTag("a", "Calma", 1, 1)), start).crafts)
    }

    @Test
    fun `lo que se termina hoy se ve acabado manana`() {
        val today = day0.toString()
        var v = Village(levels = mapOf("huerto" to 1)).raise("huerto", today).raise("forja", today)
        assertEquals(mapOf("huerto" to 2, "forja" to 1), v.levels)
        assertEquals(mapOf("huerto" to 1), v.levelsSeen(today))
        v = v.raise("mercado", day0.minusDays(1).toString())
        assertEquals("lo de ayer ya se ve", mapOf("huerto" to 1, "mercado" to 1), v.levelsSeen(today))
        val tomorrow = day0.plusDays(1).toString()
        assertEquals(v.levels, v.levelsSeen(tomorrow))
        assertEquals(v.levels, v.raise("forja", tomorrow).levelsSeen(tomorrow))
    }

    @Test
    fun `una meditacion medida y marcada como tarea cuenta una vez`() {
        val health = listOf(DayHealth(day0.toString(), mapOf(Metric.CALM_MIN to 15.0)))
        var s = engine.creditHealth(connected(), health, start)
        s = engine.creditTasks(s, tasks(TaskTag("a", "Meditar", 1, 1)), start)
        repeat(2) { s = engine.creditHealth(s, health, start) }
        assertEquals(15.0, s.days.getValue(day0.toString()).metrics[Metric.CALM_MIN])
        assertEquals(60.0, s.attributePoints.getValue(Attribute.INTELIGENCIA), 1e-9)
        s = engine.creditTasks(s, tasks(TaskTag("a", "Meditar", 2, 2)), start)
        repeat(2) { s = engine.creditHealth(s, health, start) }
        assertEquals("si la tarea dice más, vale la tarea", 20.0, s.days.getValue(day0.toString()).metrics[Metric.CALM_MIN])
        assertEquals(80.0, s.attributePoints.getValue(Attribute.INTELIGENCIA), 1e-9)
    }

    @Test
    fun `los oficios suben, se corrigen y ayudan`() {
        val s = engine.creditTasks(connected(), tasks(TaskTag("g", "Guitarra", 9, 9)), start)
        assertEquals(9.0, s.crafts["musica"])
        assertTrue(engine.craftLevel(s, "musica") >= 2)
        assertTrue(engine.multiplier(s, Stat.HEAL) > engine.multiplier(connected(), Stat.HEAL))
        val less = engine.creditTasks(s, tasks(TaskTag("g", "Guitarra", 9, 4)), start)
        assertEquals(4.0, less.crafts["musica"])
        val moved = engine.changeTagRule(less, "g", TagRule("dibujo"), start)
        assertEquals(mapOf("dibujo" to 4.0), moved.crafts)
        assertEquals(emptyMap<String, Double>(), engine.changeTagRule(moved, "g", TagRule(null), start).crafts)
    }

    @Test
    fun `una etiqueta que deja de compartirse conserva lo que tenía`() {
        val before = engine.creditTasks(connected(), tasks(TaskTag("g", "Guitarra", 3, 3), TaskTag("a", "Meditar", 1, 1)), start)
        val gone = engine.creditTasks(before, tasks(TaskTag("a", "Meditar", 2, 2)), start)
        assertEquals("falta no es cero", 3.0, gone.crafts["musica"])
        assertEquals("la otra sí se sustituye", 2.0, gone.crafts["meditacion"])
        assertEquals(listOf("a"), engine.lastTasks(gone)!!.tags.filter { !it.kept }.map { it.id })
        assertEquals("repetir no cambia nada", gone, engine.creditTasks(gone, tasks(TaskTag("a", "Meditar", 2, 2)), start))

        val none = engine.creditTasks(gone, tasks(), start)
        assertEquals("sin ninguna compartida, tampoco", gone.crafts, none.crafts)

        val back = engine.creditTasks(none, tasks(TaskTag("g", "Guitarra", 5, 5)), start)
        assertEquals("al volver sigue con el mismo id y sustituye", 5.0, back.crafts["musica"])
        assertEquals(listOf("g"), engine.lastTasks(back)!!.tags.filter { !it.kept }.map { it.id })
    }

    private val today = day0.toString()
    private fun GameState.essence() = listOf(gold, iron, attributePoints.filterValues { it > 0 }, crafts, library, village, regions, totals, days.getValue(today).missionsDone, days.getValue(today).metrics)

    @Test
    fun `desmarcar devuelve todo lo que dio y volver a marcar lo da otra vez`() {
        val calm = engine.content.missions.first { it.metric == Metric.CALM_MIN && it.kind == MissionKind.DAILY && it.target <= 20 }
        fun day(done: Int) = listOf(DayTasks(today, listOf(TaskLevel("essential", "Esencial", 1, done)), tags = listOf(TaskTag("a", "Meditar", 2, 2 * done), TaskTag("l", "Leer", 40, 40 * done))))
        val clean = engine.connectTasks(engine.newGame("tinta", start, seed = 7), Urdimbre.defaultRules, start).let { s ->
            s.copy(gold = 5, iron = 5, library = Library(loose = 290.0), days = s.days + (today to s.days.getValue(today).copy(missions = listOf(calm.id), owed = mapOf("arcanista" to Owed(20, engine.talents.pointsForLevel(3))))))
        }
        val start0 = engine.creditTasks(clean, day(0), start)
        val done = engine.creditTasks(start0, day(1), start)
        assertTrue(calm.id in done.days.getValue(today).missionsDone && done.gold > start0.gold)
        assertTrue(done.regions.getValue("arcanista").learned.size >= 3 && done.library.books.isNotEmpty() && done.crafts["meditacion"] == 2.0)
        val undone = engine.creditTasks(done, day(0), start)
        assertEquals(start0.essence(), undone.essence())
        assertEquals(start0.days.getValue(today).owed, undone.days.getValue(today).owed)
        assertEquals(1, undone.chronicle.count { "Has desmarcado algo en Urdimbre" in it.text })
        assertEquals("sin duplicar", done.essence(), engine.creditTasks(undone, day(1), start).essence())

        val spent = engine.creditTasks(done.copy(gold = 3, iron = 0), day(0), start)
        assertEquals("nunca en negativo", 0L to 0L, spent.gold to spent.iron)
        assertEquals("vuelve lo que se devolvió", 3L to 0L, engine.creditTasks(spent, day(1), start).let { it.gold to it.iron })
    }

    @Test
    fun `lo medido por otra app se queda al desmarcar`() {
        val health = listOf(DayHealth(today, mapOf(Metric.CALM_MIN to 15.0)))
        var s = engine.creditHealth(engine.creditTasks(connected(), tasks(TaskTag("a", "Meditar", 2, 2)), start), health, start)
        assertEquals(20.0, s.days.getValue(today).metrics[Metric.CALM_MIN])
        s = engine.creditTasks(s, tasks(TaskTag("a", "Meditar", 2, 0)), start)
        assertEquals(15.0, s.days.getValue(today).metrics[Metric.CALM_MIN])
        assertEquals(60.0, s.attributePoints.getValue(Attribute.INTELIGENCIA), 1e-9)
        assertEquals(1.0, s.crafts["meditacion"])
    }

    @Test
    fun `una tarea sin fecha que se desmarca tambien se quita`() {
        fun day(done: Int, vararg tags: TaskTag) = listOf(DayTasks(today, listOf(TaskLevel("essential", "Esencial", 3, done)), tags = tags.toList(), blank = if (tags.isEmpty()) setOf("a") else emptySet()))
        val done = engine.creditTasks(connected(), day(2, TaskTag("a", "Meditar", 1, 1)), start)
        assertEquals("si no se ha desmarcado nada, se conserva", 1.0, engine.creditTasks(done, day(2), start).crafts["meditacion"])
        assertEquals(null, engine.creditTasks(done, day(1), start).crafts["meditacion"])
    }

    @Test
    fun `meditar sube lo mismo venga de donde venga`() {
        fun health(minutes: Double) = engine.creditHealth(connected(), listOf(DayHealth(today, mapOf(Metric.CALM_MIN to minutes))), start)
        fun tagged(times: Int) = engine.creditTasks(connected(), tasks(TaskTag("a", "Meditar", times, times)), start)
        for (n in 1..6) {
            val (a, b) = health(n * 10.0) to tagged(n)
            assertEquals(a.crafts, b.crafts)
            assertEquals(a.attributePoints, b.attributePoints)
            assertEquals(a.days.getValue(today).missionsDone, b.days.getValue(today).missionsDone)
        }
        assertEquals("cada diez minutos, hasta 45 al día", listOf(null, 1.0, 1.0, 4.0, 4.0), listOf(9.0, 10.0, 19.0, 45.0, 90.0).map { health(it).crafts["meditacion"] })
    }

    @Test
    fun `cambiar de nombre una etiqueta no la cambia de oficio`() {
        val s = engine.creditTasks(connected(), tasks(TaskTag("g", "Guitarra", 3, 3)), start)
        val renamed = engine.creditTasks(s, tasks(TaskTag("g", "Meditar", 3, 3)), start)
        assertEquals(s.crafts, renamed.crafts)
        assertEquals("Meditar", engine.lastTasks(renamed)!!.tags.single().name)
    }

    @Test
    fun `dos etiquetas en el mismo oficio no se suman`() {
        val s = engine.creditTasks(connected(), tasks(TaskTag("g", "Guitarra", 3, 3), TaskTag("p", "Piano", 2, 2)), start)
        assertEquals(3.0, s.crafts["musica"])
    }
}
