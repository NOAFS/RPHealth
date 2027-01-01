package io.github.noafs.rphealth.core

import kotlinx.serialization.Serializable

@Serializable
data class Item(
    val slot: Slot,
    val rarity: Int,
    val level: Int,
    /** Solo en las armas: la zona a la que pertenece y, si es híbrida, la segunda. */
    val region: String? = null,
    val second: String? = null,
    val aura: Aura = Aura.NORMAL,
    /** Lo que ya se ha ido de la maldición, de 0 a 1. */
    val lifted: Double = 0.0,
    /** Lo que llevaba antes de que este, maldito, se le pegara. Lo recupera al irse la maldición. */
    val covers: Item? = null,
    /** Solo en la armadura y las botas. */
    val weight: Weight? = null,
)

/** Una combinación de talentos guardada por la persona. */
@Serializable
data class Build(val name: String, val talents: List<String> = emptyList())

@Serializable
enum class EventKind { STORY, VICTORY, DEFEAT, LOOT, HEALTH, VILLAGE, DUNGEON, MISSION, FAMILIAR, CAMP, TALENT, SPELL, RELIC, CRAFT, SECRET, TRAP, ALLY, CURSE, NEIGHBOR, WORK, LEVEL, LEARN }

/** Dónde se lee un suceso: la historia y el camino, en la crónica; lo que crece, en la pantalla Evolución. */
enum class Page { STORY, ROAD, GROWTH }

/** [count] agrupa sucesos repetidos seguidos (por ejemplo, varias derrotas ante el mismo monstruo). */
@Serializable
data class Event(val time: Long, val kind: EventKind, val text: String, val count: Int = 1) {
    val page get() = when (kind) {
        EventKind.STORY, EventKind.VICTORY, EventKind.ALLY, EventKind.NEIGHBOR, EventKind.FAMILIAR -> Page.STORY
        EventKind.DEFEAT, EventKind.DUNGEON, EventKind.CAMP, EventKind.SECRET, EventKind.TRAP -> Page.ROAD
        else -> Page.GROWTH
    }

    /** Los hitos del héroe: niveles, talentos, hechizos y equipo. */
    val isMilestone get() = kind in MILESTONES
    /** La historia y los hitos no se borran nunca. */
    val isKept get() = page == Page.STORY || isMilestone

    companion object {
        private val MILESTONES = setOf(EventKind.LEVEL, EventKind.LEARN, EventKind.SPELL, EventKind.LOOT)
    }
}

/** Un combate acabado, para la crónica. El texto se escribe al enseñarlo. */
@Serializable
data class Fight(val time: Long, val stage: Int, val won: Boolean, val lost: Int, val gold: Long = 0, val iron: Long = 0, val xp: Int = 0)

/** El último combate, turno a turno, para poder verlo. */
/** [potion]: la vida que le dio la poción de antes de pelear, ya contada en [heroStart]. */
@Serializable
data class Replay(val time: Long, val stage: Int, val won: Boolean, val heroMax: Int, val heroStart: Int, val enemyMax: Int, val power: Int, val turns: List<Turn>, val potion: Int = 0)

@Serializable
enum class Stance(private val es: String, private val en: String, private val textEs: String, private val textEn: String) {
    PRUDENTE("Prudente", "Careful", "Más defensa, menos ataque", "More defense, less attack"),
    EQUILIBRADA("Equilibrada", "Balanced", "Sin cambios", "No changes"),
    AUDAZ("Audaz", "Bold", "Más ataque, menos defensa", "More attack, less defense");

    fun label(t: Language) = t(es, en)
    fun text(t: Language) = t(textEs, textEn)
}

@Serializable
enum class ForgeFocus(private val es: String, private val en: String) {
    EQUILIBRADA("Equilibrada", "Balanced"), ATAQUE("Ataque primero", "Attack first"), DEFENSA("Defensa primero", "Defense first");

    fun label(t: Language) = t(es, en)
}

/** Tareas de un nivel en un día. Los niveles los define la app de tareas; el juego no fija cuántos hay. */
@Serializable
data class TaskLevel(val id: String, val name: String, val due: Int, val done: Int)

@Serializable
data class DayTasks(
    val date: String,
    val levels: List<TaskLevel>,
    val rest: Boolean = false,
    val updatedAt: Long = 0,
    /** Vacío si no se comparte ninguna etiqueta. */
    val tags: List<TaskTag> = emptyList(),
    /** Las que se comparten y no tienen nada apuntado ese día. */
    val blank: Set<String> = emptySet(),
)

/**
 * Lo hecho en un día con una etiqueta. [minutes] solo viene si la app de tareas sabe cuánto duró. [kept]: ya no se comparte y
 * se conserva lo último que se supo.
 */
@Serializable
data class TaskTag(val id: String, val name: String, val due: Int, val done: Int, val minutes: Double? = null, val kept: Boolean = false)

/** A qué oficio va una etiqueta, o null si a ninguno. [amount] es cuántos minutos o páginas vale cada vez, si no se sabe. */
@Serializable
data class TagRule(val craft: String?, val amount: Int = 10)

/**
 * Lo que aporta al poblado completar un nivel entero en un día. Si es [required] y no se llega a lo que pide [needed], ese día
 * no crece. [margin] es el tanto por ciento que se puede quedar sin hacer; con 0, nada.
 */
@Serializable
data class LevelRule(val growth: Int, val required: Boolean, val margin: Int = 0) {
    /** Cuántas hay que hacer de [due]. Lo que se perdona se redondea hacia arriba, pero nunca pasa de la mitad. */
    fun needed(due: Int): Int = due - minOf((due * margin + 99) / 100, due / 2)

    companion object {
        /** A partir de aquí manda siempre la mitad. */
        const val MAX_MARGIN = 50
    }
}

@Serializable
data class DayHealth(val date: String, val metrics: Map<Metric, Double>)

/** Victorias a las que les falta parte de sus puntos de talento, y cuántos puntos. */
@Serializable
data class Owed(val wins: Int = 0, val points: Double = 0.0)

/** Lo que pagó un reto. */
@Serializable
data class Prize(val gold: Long, val iron: Long)

/** Un rato de meditación hecho dentro del juego, en milisegundos. */
@Serializable
data class Sitting(val start: Long, val end: Long)

/** Lo ya abonado de cada día. Permite repetir una sincronización sin contar nada dos veces. */
@Serializable
data class DayLedger(
    val metrics: Map<Metric, Double> = emptyMap(),
    val attributePoints: Map<Attribute, Double> = emptyMap(),
    val energy: Double = 0.0,
    val villageGrowth: Double = 0.0,
    /** La parte ganada moviéndose. Las tareas no la quitan: ese día cuenta lo que más haya aportado. */
    val activityGrowth: Double = 0.0,
    val tasks: DayTasks? = null,
    /** Los retos de ese día. Se eligen una vez, para que no cambien con lo que se va haciendo. */
    val missions: List<String> = emptyList(),
    val missionsDone: Set<String> = emptySet(),
    val dungeonDone: Boolean = false,
    /** Los golpes contados que ha gastado, como las flechas especiales. */
    val rare: Int = 0,
    /** Lo que dicen las etiquetas, que ya está contado en [metrics]. */
    val fromTags: Map<Metric, Double> = emptyMap(),
    val crafts: Map<String, Double> = emptyMap(),
    /** Lo más que ha crecido el poblado ese día, que ya se ha trabajado. Desmarcar y volver a marcar no da más trabajo. */
    val worked: Double = 0.0,
    /** Lo grande que pasó ese día: subir de nivel, vencer a un jefe o aprender de un libro. */
    val marks: Set<EventKind> = emptySet(),
    /** Por zona, lo que se añadirá si ese día acaba cumpliendo el hábito de la zona. Al añadirlo, se borra. */
    val owed: Map<String, Owed> = emptyMap(),
    /** Por zona, lo que ya se ha añadido por cumplirlo. Es lo que se quita si resulta que no se cumplió. */
    val extra: Map<String, Owed> = emptyMap(),
    /** Lo que pagó cada reto cumplido, o lo que se devolvió si se deshizo: es lo que vuelve a dar si se cumple otra vez. */
    val prizes: Map<String, Prize> = emptyMap(),
    /** Los minutos de meditación medidos, sin las etiquetas. null si ese día aún no se han leído. */
    val calm: Double? = null,
    /** El nivel más alto que se le ha visto ese día. 0 si no se apuntó. */
    val level: Int = 0,
)

/** Cómo acabó un día el héroe: su nivel, si se sabe, y lo subido entrenando. */
@Serializable
data class Growth(val level: Int? = null, val trained: Map<Attribute, Int> = emptyMap())

@Serializable
data class Village(
    val growth: Double = 0.0,
    val levels: Map<String, Int> = emptyMap(),
    /** Edificio elegido por la persona; si es null se construye el más atrasado. */
    val nextChoice: String? = null,
    /** El último día en que se terminó algo, y cómo estaba todo antes. Es lo que se ve hasta el día siguiente. */
    val builtOn: String? = null,
    val levelsBefore: Map<String, Int> = emptyMap(),
) {
    fun levelsSeen(today: String): Map<String, Int> = if (builtOn != null && builtOn >= today) levelsBefore else levels

    /** [id] sube un nivel con lo hecho en [date]. */
    fun raise(id: String, date: String): Village {
        val isOld = builtOn != null && date < builtOn
        fun Map<String, Int>.up() = this + (id to (this[id] ?: 0) + 1)
        return copy(levels = levels.up(), builtOn = if (isOld) builtOn else date, levelsBefore = if (isOld) levelsBefore.up() else if (date == builtOn) levelsBefore else levels)
    }

    /** Lo que subió en [date], si es lo último que se hizo. */
    fun raised(date: String): Set<String> = if (date != builtOn) emptySet() else levels.keys.filter { levels.getValue(it) > (levelsBefore[it] ?: 0) }.toSet()

    /** Deshace el último nivel de [id], que queda elegido para volver a subir. */
    fun lower(id: String): Village {
        val next = levels.getValue(id).let { if (it > 1) levels + (id to it - 1) else levels - id }
        return if (next == levelsBefore) copy(levels = next, nextChoice = id, builtOn = null, levelsBefore = emptyMap()) else copy(levels = next, nextChoice = id)
    }
}

@Serializable
data class Totals(val victories: Int = 0, val defeats: Int = 0, val goldEarned: Long = 0, val missions: Int = 0, val secrets: Int = 0, val traps: Int = 0, /** Lo hecho desde que empezó. */ val habits: Map<Metric, Double> = emptyMap())

@Serializable
enum class HeroStatus { FIGHTING, RESTING, CAMPING }

@Serializable
data class GameState(
    val version: Int = VERSION,
    val startDate: String,
    val lastTick: Long,
    val lastDate: String,
    val rng: Long,
    val heroId: String,
    val heroName: String,
    val figure: Figure = Figure.HERO,
    /** Nombres cambiados de aliados y familiares, por su id. */
    val names: Map<String, String> = emptyMap(),
    /** Lo que se ha ganado entrenando. */
    val attributePoints: Map<Attribute, Double> = emptyMap(),
    val xp: Double = 0.0,
    /** El reparto de los puntos de nivel hecho a mano, cuando había [givenAt] puntos. Lo que falta es de la stat de su clase. Vacío: se reparten solos. */
    val given: Map<Attribute, Int> = emptyMap(),
    val givenAt: Int = 0,
    /** Qué ejercicio sube la fuerza. */
    val exercise: Set<Exercise> = setOf(Exercise.STRENGTH),
    val energy: Double,
    val hpFraction: Double = 1.0,
    /** Tanto por ciento de su vida con el que pelea si no hay datos de sueño. */
    val noSleepLife: Int = 50,
    val restTicks: Int = 0,
    val status: HeroStatus = HeroStatus.FIGHTING,
    val stage: Int = 0,
    val checkpoint: Int = 0,
    val bestStage: Int = 0,
    /** Día en que llegó a [bestStage]. */
    val bestSince: String = startDate,
    val gold: Long = 0,
    val iron: Long = 0,
    /** Zona del mapa en la que se entrena ahora, y talento al que se quiere llegar. */
    val region: String = "",
    val goal: String? = null,
    val regions: Map<String, RegionProgress> = emptyMap(),
    val builds: List<Build> = emptyList(),
    /** Zonas que puede reiniciar. Cada nivel da una. */
    val resets: Int = 1,
    /** null: el héroe elige sus talentos solo. */
    val activeBuild: Int? = null,
    /** La mejor arma de cada zona. En combate usa la que más convenga contra cada enemigo. */
    val weapons: Map<String, Item> = emptyMap(),
    /** La zona de [weapons] cuya arma lleva siempre. null: elige el héroe. */
    val wields: String? = null,
    /** Los últimos ratos de meditación hechos aquí. */
    val sittings: List<Sitting> = emptyList(),
    val gear: Map<Slot, Item> = emptyMap(),
    /** El temple es del hueco, no del objeto: cambiar de equipo no hace perder lo forjado. */
    val temper: Map<Slot, Int> = emptyMap(),
    val familiars: Map<String, Double> = emptyMap(),
    val familiarChoice: String? = null,
    val stance: Stance = Stance.EQUILIBRADA,
    val forgeFocus: ForgeFocus = ForgeFocus.EQUILIBRADA,
    val dungeonBest: Int = 0,
    val village: Village = Village(),
    val tasksEnabled: Boolean = false,
    /** Primer día que cuenta con tareas. Lo de antes de conectar ya se abonó con la actividad. */
    val tasksSince: String? = null,
    val levelRules: Map<String, LevelRule> = emptyMap(),
    val library: Library = Library(),
    val tagRules: Map<String, TagRule> = emptyMap(),
    /** Veces que se ha practicado cada oficio. */
    val crafts: Map<String, Double> = emptyMap(),
    /** Sin identificar, por orden de llegada. */
    val unknown: List<Item> = emptyList(),
    val appraisal: Appraisal = Appraisal(),
    val provisions: Double = 0.0,
    /** Los vencidos que se han levantado para seguirle, como «linde/0». */
    val raised: Set<String> = emptySet(),
    /** Combates ganados junto a cada aliado reclutado. */
    val allies: Map<String, Double> = emptyMap(),
    /** null: va el que tenga más nivel. */
    val allyChoice: String? = null,
    /** El peso que pide la persona. null: el de su personaje. */
    val wears: Weight? = null,
    /** El peso de la pieza que lleva siempre en cada hueco, si la ha elegido la persona. Si aparece otra mejor de ese peso, ocupa su sitio. */
    val keeps: Map<Slot, Weight> = emptyMap(),
    /** Lo mejor que tiene de los otros pesos, guardado. */
    val spare: List<Item> = emptyList(),
    /** Quién vive en el poblado y cuánto ha trabajado en cada edificio. */
    val neighbors: Map<String, Map<String, Double>> = emptyMap(),
    /** Victorias desde que hay un edificio libre y no ha llegado nadie. */
    val vacancy: Int = 0,
    /** Quién trabaja en cada edificio, si lo ha elegido la persona. Los demás se reparten solos. */
    val posts: Map<String, String> = emptyMap(),
    /** El encargo de cada edificio, si la persona ha elegido uno. */
    val orders: Map<String, String> = emptyMap(),
    /** Trabajo hecho de la pieza que hay a medias en cada edificio. */
    val bench: Map<String, Double> = emptyMap(),
    val store: Map<String, Double> = emptyMap(),
    val potions: Int = 0,
    /** Lo que han mejorado sus flechas en el poblado. */
    val fletching: Int = 0,
    /** Las almas de sus últimas victorias, y la parte de su barra que le quedó del último combate. */
    val souls: Int = 0,
    val carried: Double = 0.0,
    /** Con qué talentos ha jugado, y las zonas que puede repartir gratis porque han cambiado. */
    val edition: Int = 0,
    val renewed: Set<String> = emptySet(),
    /** Como el temple, es del hueco y no del objeto. */
    val enchants: Map<Slot, Int> = emptyMap(),
    val days: Map<String, DayLedger> = emptyMap(),
    /** Cómo iba creciendo en los días que ya no están en [days]. Sin datos de salud. */
    val growth: Map<String, Growth> = emptyMap(),
    /** Cuántos de esos días hizo cada cosa. */
    val practiced: Map<Metric, Int> = emptyMap(),
    val totals: Totals = Totals(),
    val chronicle: List<Event> = emptyList(),
    val fights: List<Fight> = emptyList(),
    val replay: Replay? = null,
) {
    fun build(): Build? = activeBuild?.let(builds::getOrNull)

    companion object {
        const val VERSION = 6
    }
}
