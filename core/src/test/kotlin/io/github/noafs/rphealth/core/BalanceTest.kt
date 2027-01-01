package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Juega meses enteros con varios perfiles para que un cambio en content.json no rompa el ritmo del juego.
 * Con `./gradlew :core:test --tests '*BalanceTest*' -i` se ve el progreso de cada perfil.
 */
class BalanceTest {
    private val little = mapOf(Metric.STEPS to 3000.0, Metric.SLEEP_MIN to 360.0)
    private val average = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 430.0, Metric.EXERCISE_MIN to 8.0, Metric.RUN_MIN to 6.0, Metric.CALM_MIN to 4.0)
    private val active = mapOf(
        Metric.STEPS to 13000.0, Metric.SLEEP_MIN to 460.0,
        Metric.RUN_MIN to 35.0, Metric.EXERCISE_MIN to 20.0, Metric.CALM_MIN to 8.0,
    )
    /** Quien llega a todos los topes. */
    private val restless = mapOf(Metric.STEPS to 20000.0, Metric.SLEEP_MIN to 480.0, Metric.RUN_MIN to 60.0, Metric.EXERCISE_MIN to 60.0, Metric.CALM_MIN to 30.0)
    private val storyLength = Content.default.zones.size * Content.default.rules.stagesPerZone

    @Test
    fun `mas actividad llega mas lejos`() {
        val reached = listOf(emptyMap(), little, average, active).map { play(it, "egida", 90).last() }
        assertTrue("$reached", reached.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun `la historia dura unos meses para quien no se para`() {
        // La Pícara que se mueve poco ronda los 434 días, y con solo tres historias la suerte puede sumar unos cuantos más.
        val profiles = listOf(restless to 85..130, active to 100..150, average to 120..200, little to 330..450)
        for (hero in Content.default.heroes) for ((day, expected) in profiles) {
            val runs = (1..3).map { play(hero.id, List(500) { day }, seed = it * 977L, until = storyLength) }
            val ends = runs.map { stages -> stages.indexOfFirst { it >= storyLength } + 1 }
            assertTrue("${hero.id}, ${day[Metric.STEPS]} pasos: termina los días $ends", ends.all { it > 0 } && ends.average().toInt() in expected)
            // Quien entrena algo no suele quedarse un mes en el mismo sitio. Es la media: un jefe con mala suerte puede costar más. El Arcanista ronda los 28.
            val stuck = runs.zip(ends).map { (stages, end) -> stages.take(end).groupingBy { it }.eachCount().values.max() }.average()
            if (day != little) assertTrue("${hero.id}, ${day[Metric.STEPS]} pasos: $stuck días en la misma etapa", stuck <= 32)
        }
    }

    @Test
    fun `si la persona se para el heroe se para, y al volver sigue`() {
        for (hero in Content.default.heroes) {
            val stages = play(hero.id, List(60) { active } + List(60) { emptyMap() } + List(60) { active })
            val (before, stopped, after) = listOf(stages[59], stages[119] - stages[59], stages[179] - stages[119])
            assertTrue("${hero.id}: $before etapas, $stopped parado y $after al volver", stopped <= 20 && after >= stopped * 3)
        }
    }

    @Test
    fun `en diez dias se conoce la segunda zona`() {
        for (hero in Content.default.heroes) assertTrue(hero.id, play(average, hero.id, 10).last() >= Content.default.rules.stagesPerZone)
    }

    @Test
    fun `entrenar lo suyo se nota en cada clase`() {
        val sports = mapOf(Attribute.FUERZA to Metric.EXERCISE_MIN, Attribute.AGILIDAD to Metric.RUN_MIN, Attribute.INTELIGENCIA to Metric.CALM_MIN)
        val walks = mapOf(Metric.STEPS to 8000.0, Metric.SLEEP_MIN to 430.0)
        for (hero in Content.default.heroes) {
            val region = Content.default.regions.first { it.id == hero.region }
            fun far(more: Map<Metric, Double>) = (1..3).map { play(walks + more, hero.id, 60, seed = it * 977L).takeLast(30).average() }.average()
            val trained = far(mapOf(sports.getValue(region.main) to 30.0))
            val idle = far(emptyMap())
            assertTrue("${hero.id}: entrenando $trained, solo andando $idle", trained > idle * 1.1)
        }
    }

    @Test
    fun `ningun peso deja atras a un personaje`() {
        for (hero in Content.default.heroes) {
            val reached = Weight.entries.associateWith { w -> (1..4).map { play(average, hero.id, 60, w, it * 977L).takeLast(30).average() }.average() }
            // Con metal los hechizos cuestan más, y quien vive de ellos lo nota más que nadie.
            val least = if (Content.default.resource(hero).casts) 0.7 else 0.8
            assertTrue("${hero.id}: $reached", reached.values.min() >= reached.values.max() * least)
        }
    }

    /** Un encargo cambia en qué se trabaja: ni acorta la historia ni la estropea. */
    @Test
    fun `los encargos del poblado no aceleran la historia`() {
        val sets = listOf<(Building) -> Order?>({ null }, { it.orders.getOrNull(1) }, { it.orders.lastOrNull() }, { b -> b.orders.firstOrNull { it.saves?.building == "torre" || it.id == "gemas" || it.id == "hierbas" } })
        for (hero in listOf("egida", "tejo", "tinta")) {
            val ends = sets.map { pick ->
                val orders = Content.default.buildings.mapNotNull { b -> pick(b)?.let { b.id to it.id } }.toMap()
                // Con pocas historias manda la suerte: una sola puede durar un 10 % más o menos.
                (1..12).toList().parallelStream().map { play(hero, List(500) { average }, seed = it * 977L, until = storyLength, orders = orders).size }.toList().average()
            }
            println("encargos, $hero: $ends")
            assertTrue("$hero: $ends", ends.drop(1).all { it in ends[0] * 0.9..ends[0] * 1.2 })
        }
    }

    /** Etapa más lejana al acabar cada día. */
    private fun play(day: Map<Metric, Double>, hero: String, days: Int, wears: Weight? = null, seed: Long = 42): List<Int> = play(hero, List(days) { day }, wears, seed)

    private fun play(hero: String, life: List<Map<Metric, Double>>, wears: Weight? = null, seed: Long = 42, until: Int = Int.MAX_VALUE, orders: Map<String, String> = emptyMap()): List<Int> {
        val engine = Engine(zoneId = ZoneOffset.UTC)
        val start = LocalDate.of(2027, 1, 1)
        fun at(d: Int, hour: Int) = start.plusDays(d.toLong()).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        var s = engine.wear(engine.newGame(hero, at(0, 8), seed = seed), wears).copy(orders = orders)
        val stages = mutableListOf<Int>()
        for ((d, day) in life.withIndex()) {
            if (s.bestStage >= until) break
            val date = start.plusDays(d.toLong()).toString()
            val sleep = day.filterKeys { it == Metric.SLEEP_MIN }
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, sleep)), at(d, 9)), at(d, 9))
            s = engine.advance(engine.creditHealth(s, listOf(DayHealth(date, day)), at(d, 21)), at(d, 21))
            stages += s.bestStage
        }
        val marks = listOf(1, 3, 7, 14, 30, 60, 90, 180, 240, 365).filter { it <= stages.size }.joinToString { "día $it: ${stages[it - 1]}" }
        println("${life.first()[Metric.STEPS]?.toInt() ?: 0} pasos, $hero: $marks | nivel ${engine.heroLevel(s)}, energía ${s.energy.toInt()}, derrotas ${s.totals.defeats}, poblado ${s.village.levels}, ropa ${wears ?: "suya"} ${s.gear.mapValues { "${it.value.rarity}/${it.value.level}" }}, profesiones ${engine.trades.workers(s).map { (b, n) -> "${b.id} ${engine.trades.level(s, n, b)}" }}, almacén ${s.store.mapValues { it.value.toInt() }}, pociones ${s.potions}, flechas ${s.fletching}, encantos ${s.enchants}")
        return stages
    }
}
