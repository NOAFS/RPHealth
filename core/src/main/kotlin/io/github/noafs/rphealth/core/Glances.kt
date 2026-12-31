package io.github.noafs.rphealth.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** Qué se dibuja junto a la frase. */
enum class Drawing { STEPS, EXERCISE, RUN, CALM, SLEEP, READING, BOSS, LEVEL, SPELL, MISSION, ROAD }

/** Una frase para la pantalla de inicio. [quiet] dice lo mismo sin cifras, porque esa pantalla la ve cualquiera. */
data class Line(val text: String, val quiet: String, val drawing: Drawing)

/** Lo hecho un día, de 0 a 1 cada hábito, y lo grande que pasó. */
data class DayBar(val date: LocalDate, val parts: Map<Metric, Double>, val marks: Set<EventKind>) {
    val total get() = parts.values.sum()
}

/** Un hábito hoy. [done] llega a 1 con lo que pide el reto del día o, si no hay, con lo de siempre. */
data class Habit(val metric: Metric, val done: Double)

/** Lo que cuentan los widgets de la partida. No la cambian. */
class Glances(private val engine: Engine) {
    private val content = engine.content
    private val tr = content.language

    /** Los últimos [count] días, el de hoy al final. */
    fun bars(s: GameState, today: LocalDate, count: Int): List<DayBar> = (count - 1 downTo 0).map { back ->
        val date = today.minusDays(back.toLong())
        val day = s.days[date.toString()] ?: DayLedger()
        val parts = IN_BARS.associateWith { m -> min(1.0, (day.metrics[m] ?: 0.0) / full(m)) }.filterValues { it > 0 }
        DayBar(date, parts, day.marks)
    }

    /** Con cuánto se llena la parte de cada hábito en la barra de un día. */
    private fun full(m: Metric): Double = when (m) {
        Metric.STEPS -> content.rules.stepsCap
        Metric.READING_PAGES -> FULL_PAGES
        else -> content.rules.activeDay.getValue(m)
    }

    /** Lo ganado hoy, en pocas palabras y de más a menos corriente. */
    fun gained(s: GameState, today: LocalDate): List<Line> = buildList {
        val day = s.days[today.toString()] ?: DayLedger()
        val energy = engine.stats.stepEnergy(day.metrics)
        if (energy >= 1) add(Line(tr("+${tr.number(energy)} de energía", "+${tr.number(energy)} energy"), tr("Más energía", "More energy"), Drawing.STEPS))
        val wins = s.fights.count { it.won && engine.dateOf(it.time) == today }
        if (wins > 0) add(Line(if (wins == 1) tr("1 victoria", "1 win") else tr("${tr.number(wins)} victorias", "${tr.number(wins)} wins"), tr("Victorias", "Wins"), Drawing.BOSS))
        val trained = day.attributePoints.filterValues { it >= 1 }.keys
        if (trained.isNotEmpty()) tr("Más ", "More ").plus(trained.joinToString(tr(" y ", " and ")) { it.label(tr).lowercase() }).let { add(Line(it, it, Drawing.EXERCISE)) }
    }

    /** Los hábitos que mueven el juego. La lectura, solo si la usa. */
    fun habits(s: GameState, today: LocalDate): List<Habit> {
        val now = s.days[today.toString()]?.metrics.orEmpty()
        val asked = engine.missionsFor(s, today).associate { it.metric to it.target }
        return HABITS.filter { it != Metric.READING_PAGES || engine.hasReading(s) }
            .map { m -> Habit(m, min(1.0, (now[m] ?: 0.0) / (asked[m] ?: goal(m)))) }
    }

    private fun goal(m: Metric): Double = content.rules.habitDone.getValue(m)

    /** Lo que tiene más a mano o, si hace días que no toca algo que hacía, eso. */
    fun suggestion(s: GameState, today: LocalDate): Line {
        val day = s.days[today.toString()] ?: DayLedger()
        val closest = engine.missionsFor(s, today)
            // Lo dormido ya no se puede cambiar hasta mañana.
            .filter { it.id !in day.missionsDone && it.metric != Metric.SLEEP_MIN && engine.missions.share(s, it, today) < 1 }
            .map { it to engine.missions.share(s, it, today) }.maxByOrNull { it.second }
        if (closest == null || closest.second < NEARLY) forgotten(s, today)?.let { return it }
        val (mission, share) = closest ?: return tr("Retos cumplidos. Lo que hagas ahora va de regalo.", "Challenges done. Anything else today is a bonus.").let { Line(it, it, Drawing.MISSION) }
        val left = engine.missions.progress(s, mission, today).let { tr.number(ceil(it.target - it.now)) }
        val isOne = left == "1"
        if (mission.kind == MissionKind.STREAK) return tr("Muévete hoy y serán varios días seguidos: un reto más.", "Move today and that's several days in a row: one more challenge.").let { Line(it, it, Drawing.EXERCISE) }
        if (mission.kind == MissionKind.TASKS) return tr("Acaba tus tareas del día y cumples un reto.", "Finish today's tasks and a challenge is done.").let { quiet ->
            Line(if (left == "0") quiet else tr("Con $left ${if (isOne) "tarea" else "tareas"} más cumples un reto.", "$left more ${if (isOne) "task" else "tasks"} will complete a challenge."), quiet, Drawing.MISSION)
        }
        return when (mission.metric) {
            Metric.STEPS -> Line(
                tr("Te faltan $left pasos para el reto de hoy.", "$left more steps and today's challenge is done."),
                if (share >= 0.5) tr("Un paseo corto y cumples el reto de hoy.", "A short walk and today's challenge is done.") else tr("Un buen paseo cumple el reto de hoy.", "A good walk will complete today's challenge."), Drawing.STEPS,
            )
            Metric.RUN_MIN -> minutes(left, isOne, tr("carrera", "running"), Drawing.RUN)
            Metric.CALM_MIN -> minutes(left, isOne, tr("calma", "calm"), Drawing.CALM)
            Metric.READING_PAGES -> Line(
                tr("Con $left ${if (isOne) "página" else "páginas"} cumples un reto.", "$left ${if (isOne) "page" else "pages"} will complete a challenge."),
                tr("Con un rato de lectura cumples un reto.", "A little reading will complete a challenge."), Drawing.READING,
            )
            else -> minutes(left, isOne, tr("ejercicio", "exercise"), Drawing.EXERCISE)
        }
    }

    private fun minutes(left: String, isOne: Boolean, what: String, drawing: Drawing) = Line(
        tr("Con $left ${if (isOne) "minuto" else "minutos"} de $what cumples un reto.", "$left ${if (isOne) "minute" else "minutes"} of $what will complete a challenge."),
        tr("Con un rato de $what cumples un reto.", "A little $what will complete a challenge."), drawing,
    )

    /** Algo que hacía y lleva unos días sin hacer. Lo que dejó hace mucho no se le recuerda. */
    private fun forgotten(s: GameState, today: LocalDate): Line? {
        val (metric, gap) = listOf(Metric.RUN_MIN, Metric.EXERCISE_MIN, Metric.CALM_MIN, Metric.READING_PAGES).mapNotNull { m ->
            val done = s.days.filter { (date, day) -> date <= today.toString() && (day.metrics[m] ?: 0.0) > 0 }.keys
            if (done.size < 2) return@mapNotNull null
            m to ChronoUnit.DAYS.between(LocalDate.parse(done.max()), today).toInt()
        }.filter { it.second in FORGOTTEN }.maxByOrNull { it.second } ?: return null
        fun line(es: String, en: String, whyEs: String, whyEn: String, drawing: Drawing) =
            Line(tr("Hace $gap días que no $es. $whyEs", "It's been $gap days since you last $en. $whyEn"), tr("Hace días que no $es. $whyEs", "It's been days since you last $en. $whyEn"), drawing)
        return when (metric) {
            Metric.RUN_MIN -> line("corres", "ran", "Un rato le da agilidad.", "A short run gives them agility.", Drawing.RUN)
            Metric.EXERCISE_MIN -> line("entrenas", "trained", "Un rato le da fuerza.", "A short session gives them strength.", Drawing.EXERCISE)
            Metric.CALM_MIN -> line("meditas", "meditated", "Un rato le da inteligencia.", "A short while gives them intelligence.", Drawing.CALM)
            else -> line("lees", "read", "Le quedan cosas por aprender.", "There is more for them to learn.", Drawing.READING)
        }
    }

    /** Algo bueno que decir. [turn] va cambiando de frase mientras haya varias. Los totales, solo si no hay nada de estos días. */
    fun praise(s: GameState, today: LocalDate, turn: Int): Line {
        val recent = better(s, today) + thanks(s, today)
        val pool = recent.ifEmpty { totals(s, today) }
        return pool[Math.floorMod(turn, pool.size)]
    }

    /** La última semana, comparada con las de antes. Si no mejora nada, no dice nada. */
    private fun better(s: GameState, today: LocalDate): List<Line> {
        val first = s.days.keys.minOrNull()?.let(LocalDate::parse) ?: return emptyList()
        return listOf(Metric.CALM_MIN, Metric.RUN_MIN, Metric.EXERCISE_MIN, Metric.READING_PAGES, Metric.STEPS).mapNotNull { m ->
            fun week(back: Int) = (0..6).sumOf { s.days[today.minusDays(7L * back + it).toString()]?.metrics?.get(m) ?: 0.0 }
            val now = week(0)
            val before = (1..WEEKS).takeWhile { !today.minusDays(7L * it + 6).isBefore(first) }.map(::week)
            val beaten = before.takeWhile { it < now }
            if (beaten.isEmpty() || beaten.max() <= 0) return@mapNotNull null
            val (what, drawing) = when (m) {
                Metric.CALM_MIN -> tr("meditación", "meditation") to Drawing.CALM
                Metric.RUN_MIN -> tr("carrera", "running") to Drawing.RUN
                Metric.EXERCISE_MIN -> tr("ejercicio", "exercise") to Drawing.EXERCISE
                Metric.READING_PAGES -> tr("lectura", "reading") to Drawing.READING
                else -> tr("pasos", "steps") to Drawing.STEPS
            }
            val quiet = tr("Esta semana, más $what que la anterior.", "More $what this week than the week before.")
            val text = when {
                beaten.size == 1 -> quiet
                beaten.size >= WEEKS -> tr("Tu semana con más $what en dos meses.", "Your best week for $what in two months.")
                else -> tr("Tu semana con más $what en ${beaten.size + 1} semanas.", "Your best week for $what in ${beaten.size + 1} weeks.")
            }
            Line(text, quiet, drawing)
        }
    }

    /** Lo conseguido hoy, gracias a lo que ha hecho hoy. Sin nada hecho, no se le atribuye. */
    private fun thanks(s: GameState, today: LocalDate): List<Line> = buildList {
        val day = s.days[today.toString()] ?: return@buildList
        val steps = day.metrics[Metric.STEPS] ?: 0.0
        val main = listOf(Metric.RUN_MIN, Metric.EXERCISE_MIN, Metric.CALM_MIN).filter { (day.metrics[it] ?: 0.0) >= 1 }.maxByOrNull { day.metrics.getValue(it) / goal(it) }
            ?: Metric.STEPS.takeIf { steps >= FEW_STEPS } ?: return@buildList
        val amount = tr.number(day.metrics.getValue(main))
        val isOne = amount == "1"
        val (with, quietly) = when (main) {
            Metric.RUN_MIN -> tr("Con ${if (isOne) "tu minuto" else "tus $amount minutos"} de carrera", "With your $amount ${if (isOne) "minute" else "minutes"} of running") to tr("Con tu carrera", "With your run")
            Metric.EXERCISE_MIN -> tr("Con ${if (isOne) "tu minuto" else "tus $amount minutos"} de ejercicio", "With your $amount ${if (isOne) "minute" else "minutes"} of exercise") to tr("Con tu ejercicio", "With your exercise")
            Metric.CALM_MIN -> tr("Con ${if (isOne) "tu minuto" else "tus $amount minutos"} de calma", "With your $amount ${if (isOne) "minute" else "minutes"} of calm") to tr("Con tu rato de calma", "With your quiet time")
            else -> tr("Con tus $amount pasos", "With your $amount steps") to tr("Con tus pasos", "With your steps")
        }
        fun both(text: String, drawing: Drawing, quiet: String = text) = add(Line("$with, $text", "$quietly, $quiet", drawing))
        if (EventKind.VICTORY in day.marks) both(tr("ha caído un jefe.", "a boss has fallen."), Drawing.BOSS)
        val level = engine.heroLevel(s)
        if (EventKind.LEVEL in day.marks) both(tr("ha subido al nivel ${tr.number(level)}.", "your hero reached level ${tr.number(level)}."), Drawing.LEVEL, tr("ha subido de nivel.", "your hero leveled up."))
        if (EventKind.SPELL in day.marks) tr("Gracias a lo que lees, hoy ha aprendido algo nuevo.", "Thanks to your reading, your hero learned something new today.").let { add(Line(it, it, Drawing.SPELL)) }
        val challenges = day.missionsDone.size
        if (challenges > 0) both(if (challenges == 1) tr("has cumplido un reto.", "you completed a challenge.") else tr("has cumplido $challenges retos.", "you completed $challenges challenges."), Drawing.MISSION, tr("has cumplido con los retos.", "you completed your challenges."))
        val fights = (engine.stats.stepEnergy(day.metrics) / engine.energyPerFight(s)).toInt()
        if (steps >= FEW_STEPS && fights > 1) add(Line(
            tr("Tus ${tr.number(steps)} pasos le dan energía para $fights combates.", "Your ${tr.number(steps)} steps give your hero energy for $fights fights."),
            tr("Tus pasos le dan energía para seguir.", "Your steps give your hero energy to go on."), Drawing.STEPS,
        ))
    }

    /** Lo que llevan juntos desde el principio. Siempre hay algo. */
    private fun totals(s: GameState, today: LocalDate): List<Line> = buildList {
        val km = (s.totals.habits[Metric.STEPS] ?: 0.0) * KM_PER_STEP
        (if (tr == Language.ES) WALKS_ES else WALKS_EN).lastOrNull { it.first <= km }?.let { (_, walk) -> tr("Has andado $walk.", "You have walked $walk.").let { add(Line(it, it, Drawing.ROAD)) } }
        val books = s.library.books.size
        if (books > 0) add(Line(
            if (books == 1) tr("Has leído un libro con tu ${s.figure.label(Language.ES).lowercase()}.", "You have read a book with your hero.") else tr("Has leído ${tr.number(books)} libros con tu ${s.figure.label(Language.ES).lowercase()}.", "You have read ${tr.number(books)} books with your hero."),
            tr("Tu ${s.figure.label(Language.ES).lowercase()} aprende de los libros que lees.", "Your hero learns from the books you read."), Drawing.READING,
        ))
        fun hours(m: Metric, es: String, en: String, quietEs: String, quietEn: String, drawing: Drawing) {
            val hours = ((s.totals.habits[m] ?: 0.0) / 60).toInt()
            if (hours >= 2) add(Line(tr("Has $es ${tr.number(hours)} horas con tu ${s.figure.label(Language.ES).lowercase()}.", "You have $en for ${tr.number(hours)} hours with your hero."), tr(quietEs, quietEn), drawing))
        }
        hours(Metric.RUN_MIN, "corrido", "run", "Lo que has corrido ya va en sus piernas.", "All your running is in your hero's legs.", Drawing.RUN)
        hours(Metric.EXERCISE_MIN, "entrenado", "trained", "Lo que has entrenado ya va en sus brazos.", "All your training is in your hero's arms.", Drawing.EXERCISE)
        hours(Metric.CALM_MIN, "meditado", "meditated", "Tu calma ya va con tu ${s.figure.label(Language.ES).lowercase()}.", "Your calm travels with your hero.", Drawing.CALM)
        val days = max(1, ChronoUnit.DAYS.between(LocalDate.parse(s.startDate), today).toInt() + 1)
        if (isEmpty()) add(Line(
            if (days == 1) tr("Hoy empieza vuestro camino.", "Your journey together starts today.") else tr("Lleváis ${tr.number(days)} días de camino.", "You have been on the road for ${tr.number(days)} days."),
            tr("Vuestro camino sigue.", "Your journey goes on."), Drawing.ROAD,
        ))
    }

    companion object {
        /** Lo que sale en las barras, de abajo arriba. El sueño no: no se gana, da vida. */
        val IN_BARS = listOf(Metric.STEPS, Metric.EXERCISE_MIN, Metric.RUN_MIN, Metric.CALM_MIN, Metric.READING_PAGES)

        private const val FULL_PAGES = 40.0
        private const val NEARLY = 0.8
        private const val FEW_STEPS = 1000.0
        private const val WEEKS = 8
        private val FORGOTTEN = 4..14

        /** El orden en que se enseñan. */
        private val HABITS = listOf(Metric.STEPS, Metric.EXERCISE_MIN, Metric.RUN_MIN, Metric.CALM_MIN, Metric.SLEEP_MIN, Metric.READING_PAGES)
        private const val KM_PER_STEP = 0.0007

        /** Kilómetros, a ojo de pájaro entre ciudades. */
        private val WALKS_ES = listOf(
            5.0 to "lo que rodea una ciudad pequeña", 21.1 to "una media maratón", 42.2 to "una maratón", 70.0 to "de Madrid a Toledo", 160.0 to "de Madrid a Valladolid",
            300.0 to "de Madrid a Valencia", 505.0 to "de Madrid a Lisboa", 780.0 to "el Camino de Santiago entero", 1055.0 to "de Madrid a París", 1365.0 to "de Madrid a Roma", 1870.0 to "de Madrid a Berlín",
            2370.0 to "de Madrid a Atenas", 3440.0 to "de Madrid a Moscú", 5770.0 to "de Madrid a Nueva York",
        )
        private val WALKS_EN = listOf(
            5.0 to "around a small town", 21.1 to "a half marathon", 42.2 to "a marathon", 83.0 to "from London to Oxford", 160.0 to "from London to Birmingham",
            345.0 to "from London to Paris", 535.0 to "from London to Edinburgh", 780.0 to "the whole Camino de Santiago", 930.0 to "from London to Berlin", 1435.0 to "from London to Rome",
            2390.0 to "from London to Athens", 3500.0 to "the whole Appalachian Trail", 5570.0 to "from London to New York",
        )
    }
}
