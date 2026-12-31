package io.github.noafs.rphealth.core

import kotlin.math.min
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/** Atributos permanentes: solo suben, nunca bajan. */
@Serializable
enum class Attribute(private val es: String, private val en: String) {
    FUERZA("Fuerza", "Strength"), AGILIDAD("Agilidad", "Agility"), INTELIGENCIA("Inteligencia", "Intelligence");

    fun label(t: Language) = t(es, en)
}

/** Medidas diarias que llegan de los datos de salud. Los minutos y pasos son totales del día. */
@Serializable
enum class Metric { STEPS, EXERCISE_MIN, RUN_MIN, CALM_MIN, SLEEP_MIN, READING_PAGES }

/** Clases de ejercicio. La persona elige cuáles suben la fuerza. */
@Serializable
enum class Exercise(private val es: String, private val en: String) {
    STRENGTH("Pesas y fuerza", "Strength training"), YOGA("Yoga y estiramientos", "Yoga and stretching"), WALKING("Caminatas", "Walks and hikes"),
    CYCLING("Bici", "Cycling"), SWIMMING("Natación", "Swimming"), OTHER("Otros deportes", "Other sports");

    fun label(t: Language) = t(es, en)
}

/** Valores sobre los que pueden actuar héroes, familiares, edificios y posturas. */
@Serializable
enum class Stat {
    HP, ATTACK, DEFENSE, CRIT, DODGE, HEAL, LOOT, GOLD, ENERGY_COST, FORGE_COST, REST,

    /** Lo deprisa que se va una maldición. */
    CURSE,

    /** Provisiones que da el huerto cada día. */
    PROVISIONS,

    /** Ver trampas y encontrar secretos. */
    PERCEPTION,
}

/** Talentos con efecto propio en combate. value es su fuerza. */
@Serializable
enum class SpecialType {
    /** Se cura value de cada punto de daño que hace. */
    LIFESTEAL,

    /** Desvía value de los golpes y contesta con medio golpe. Quien ya sabía desviar contesta con uno entero. */
    PARRY,

    /** Lo que suma a esa respuesta, en veces su ataque, y lo que pega de más el ataque que sigue a un golpe evitado. */
    ANSWER, AFTER_PARRY,

    /** El enemigo no llega a pegar en los primeros value turnos. */
    DISTANCE,

    /** El primer golpe de cada combate se multiplica por value. */
    FIRST_BLOW,

    /** Una vez por combate, al bajar de un cuarto de vida, recupera value de la vida máxima. */
    SECOND_WIND,

    /** Pega más cuanta menos vida queda, hasta value más. */
    RAGE,

    /** Cada tres turnos, un golpe extra de value veces el ataque que ignora la defensa. */
    BOLT,

    /** Levanta a los que vence. Cada turno dan un golpe extra de value veces el ataque, y más cuantos más sean. */
    MINION,

    /** Siempre tiene ventaja de estilo. */
    SHAPESHIFT,

    // La barra. Los valores son partes de ella, menos QUIVER, que son flechas.

    /** Empieza con algo más, se llena más deprisa, caben más flechas, cuesta menos y conserva parte al gastarla. */
    HEADSTART, FILL, QUIVER, CHEAP, KEEP,

    /** Lo que gana al acertar un golpe, con un crítico, al esquivar y, una vez por combate, al bajar de media vida. */
    HIT_POWER, CRIT_POWER, DODGE_POWER, OATH,

    /** Empieza con parte de lo que le quedó del combate anterior. */
    CARRY,

    // La habilidad. Con [Special.on], solo en esos golpes si el héroe los tiene.

    /** Lo que lanza pega más. */
    CAST_POWER,

    /** Atraviesa parte de la defensa, cura, hace que el enemigo pegue menos, quema, rompe la armadura y da golpes de más. */
    PIERCE, MEND, DAZE, BURN, BREAK, FLURRY,

    /** Turnos de más que dura lo que quema, lo que enreda y la otra forma. */
    BURN_TURNS, DAZE_TURNS, FORM_TURNS,

    /** Hace perder el turno al enemigo. */
    QUAKE,

    /** Después de ella, el siguiente golpe no le hace nada. */
    HALO,

    /** El turno en que gasta la barra, recarga o está transformado, esquiva más. */
    SPEND_DODGE,

    /** La suma con dos cortes. */
    CUTS,

    /** Una vez por combate, dos en el mismo turno. */
    HOURGLASS,

    // Golpes.

    /** Pega más cada turno que pasa, y el enemigo recibe más cada turno que pasa. */
    LASTING, CURSE,

    /** Pega más a quien le queda menos de media vida. */
    FINISHER,

    /** El primer disparo es un crítico, y el combate se abre con un golpe más. */
    FIRST_CRIT, OPENING,

    /** Cada golpe envenena. */
    POISON,

    /** La última flecha, o el ataque de cada seis turnos, sale por tres. */
    VOLLEY,

    /** Golpes de más: cada tercer golpe, cada tres turnos, cada cinco, cada turno y mientras el enemigo se acerca. */
    HAMMER, FALCON, FINGER, WISP, KNIVES,

    /** Una vez por combate, le quita fuerza al enemigo y se la queda. */
    STEAL,

    /** Su aliado pega más, los dos con su séquito, y le cura parte de lo que pegan. */
    BANNER, RANKS, LEND,

    /** Cada victoria le da un alma, hasta cinco, y cada una le hace pegar más. */
    SOULS,

    /** Cada libro terminado mejora lo que lanza. */
    LIBRARY,

    // Aguantar.

    /** Se cura cada turno. */
    SAP,

    /** Recibe menos daño, siempre, de los jefes, los dos primeros turnos y tras cada golpe fuerte. */
    WARD, BOSS_WARD, VIGIL, SCARS,

    /** El primer golpe de un jefe, el primero de cualquiera, y alguno de vez en cuando, le hacen menos. */
    BOSS_FIRST, PAPER, FOREARM,

    /** Cada uno anula un golpe por combate. */
    CAPE, BELL, CAPTAIN,

    /** Después de un golpe, es más difícil que le den el siguiente. */
    STEP_BACK,
}

/** Cada estilo gana al siguiente y el último al primero. */
@Serializable
enum class Style(private val es: String, private val en: String) {
    MELEE("Cuerpo a cuerpo", "Melee"), RANGED("Distancia", "Ranged"), MAGIC("Magia", "Magic");

    fun label(t: Language) = t(es, en)

    fun beats(other: Style) = other.ordinal == (ordinal + 1) % entries.size
}

@Serializable
enum class Slot(private val es: String, private val en: String) {
    ARMA("Arma", "Weapon"), ARMADURA("Armadura", "Armor"), BOTAS("Botas", "Boots"), AMULETO("Amuleto", "Amulet");

    fun label(t: Language) = t(es, en)
}

/** Lo que pesa una pieza. En la ropa es tela, cuero o metal; en las armas, lo rápido que pegan. */
@Serializable
enum class Weight(private val es: String, private val en: String, private val clothEs: String, private val clothEn: String) {
    LIGHT("Ligera", "Light", "Tela", "Cloth"), MEDIUM("Media", "Medium", "Cuero", "Leather"), HEAVY("Pesada", "Heavy", "Metal", "Metal");

    fun label(t: Language) = t(es, en)
    fun cloth(t: Language) = t(clothEs, clothEn)
}

/** Qué clase de arma es, para dibujarla y nombrarla. Las de [twoHands] no dejan mano libre para otra cosa. */
@Serializable
enum class WeaponKind(private val es: String, private val en: String, val twoHands: Boolean = false) {
    CLUB("garrote", "club"), AXE("hacha", "axe"), GREATAXE("gran hacha", "greataxe", true), MACE("maza", "mace"), RAPIER("ropera", "rapier"), SWORD("espada", "sword"),
    BOW("arco", "bow", true), DAGGER("daga", "dagger"), TWIN("dagas gemelas", "twin daggers", true), SICKLE("hoz", "sickle"),
    STAFF("bastón", "staff", true), FISTS("puños", "fist wraps", true), BLADE("filo", "blade"), CROOK("cayado", "crook", true), BRANCH("rama", "branch"), CLAWS("garras", "claws", true),
    QUILL("pluma", "quill"), WAND("varita", "wand"), ORB("orbe", "orb"), STAR("estrella", "star");

    fun label(t: Language) = t(es, en)
}

/** Lo bien que maneja un arma, según sus stats. */
enum class Affinity { LOW, NORMAL, HIGH }

/** Lo que cambia ir vestido de un peso. Todo se reparte entre la armadura y las botas. */
@Serializable
data class ArmorRule(
    val text: String,
    /** Multiplica la vida y la defensa que da la pieza. */
    val protection: Double,
    val dodge: Double,
    /** Cuánto más cuestan los hechizos de los magos, y cada cuántas rondas más los lanza el resto. */
    val spellCost: Double,
    val spellWait: Double,
    val energy: Double,
)

@Serializable
data class WeaponRule(val text: String, val speed: Double, val pierce: Double = 0.0, val crit: Double = 0.0)

/** Subida permanente: cada [per] unidades de [metric] dan [points] puntos, hasta [dailyCap] unidades al día. */
@Serializable
data class Conversion(val metric: Metric, val attribute: Attribute, val per: Double, val points: Double, val dailyCap: Double)

/** Quien duerme [minutes] tiene ese día [life] de su vida. Entre un punto y otro va en línea recta. */
@Serializable
data class SleepPoint(val minutes: Double, val life: Double)

/** Cómo gasta su barra: al llegar al coste, flecha a flecha o convirtiéndose en otra cosa mientras se vacía. */
@Serializable
enum class Way { SPEND, QUIVER, MOON }

/** Lo que gasta un personaje al pelear, de 0 a [full]. Empieza cada combate en [start]. */
@Serializable
data class Resource(
    val id: String,
    val name: String,
    val text: String,
    val start: Double,
    /** Lo que gana cada turno, al acertar un golpe y al recibirlo. */
    val perTurn: Double = 0.0,
    val perHit: Double = 0.0,
    val perWound: Double = 0.0,
    /** Lo que gana al esquivar o desviar. */
    val perDodge: Double = 0.0,
    val cost: Double,
    val full: Double = FULL,
    val way: Way = Way.SPEND,
    /** Probabilidad de desviar un golpe con la barra vacía. Llena, el doble. */
    val parry: Double = 0.0,
    /** Cuánto más deprisa se llena cada vez que la gasta contra el mismo enemigo. */
    val learns: Double = 0.0,
    /** Las técnicas salen gratis a media barra, en vez de turnarse con la habilidad. */
    val halfway: Boolean = false,
    /** Los hechizos aprendidos se lanzan con este recurso, por turno con el propio, en vez de cada tantas rondas. */
    val casts: Boolean = false,
) {
    companion object {
        const val FULL = 100.0
    }
}

/**
 * La manera de pelear de una clase. [attack] y [life] multiplican lo suyo. Un enemigo normal tarda [reach] turnos en
 * llegar a tocarle; un jefe llega enseguida, y sus golpes se multiplican por [fromBoss].
 */
@Serializable
data class Fighting(val attack: Double = 1.0, val life: Double = 1.0, val reach: Int = 0, val fromBoss: Double = 1.0, val text: String)

/** Cuándo elige un golpe. En los que llevan vida, por debajo o por encima de [Move.below]. */
@Serializable
enum class Moment {
    /** Va justo de vida, el enemigo está a punto de caer, o aún le queda mucha. */
    HURT, FINISH, FRESH,

    /** El enemigo pega fuerte, o va muy protegido. */
    STRONG, ARMORED,

    /** No hay nada quemando al enemigo. */
    UNBURNT, ANY,
}

/**
 * Una manera de golpear. Usa la primera de su lista que venga al caso. [power] multiplica el golpe y [hits], cuántos da. El enemigo
 * pega [daze] menos y arde [burn] veces el ataque cada turno, durante [turns]; [breaks] es la armadura que le rompe.
 */
@Serializable
data class Move(
    val id: String, val name: String, val text: String, val at: Moment = Moment.ANY, val below: Double = 0.0,
    val power: Double = 1.0, val pierce: Double = 0.0, val hits: Int = 1, val heal: Double = 0.0, val dodge: Double = 0.0,
    val daze: Double = 0.0, val burn: Double = 0.0, val turns: Int = 1, val breaks: Double = 0.0,
    /** De las formas, contra qué estilo tiene ventaja la suya. */
    val style: Style? = null,
)

/** El aspecto de quien juega. Solo cambia el dibujo y las palabras. */
@Serializable
enum class Figure(private val es: String, private val en: String) {
    HERO("Héroe", "Hero"), HEROINE("Heroína", "Heroine");

    fun label(t: Language) = t(es, en)
}

/** Un personaje: su aspecto, con qué recurso pelea, en qué lo gasta y en qué zona del mapa empieza. Las [techniques] las aprende leyendo, por orden. El nombre lo pone la persona. */
@Serializable
data class HeroType(val id: String, val region: String, val text: String, val resource: String, val skill: Spell, val wears: Weight, val techniques: List<Spell>, val fighting: Fighting,
    /** Sus golpes, aquello en lo que se convierte y los que lleva contados para el día. */
    val moves: List<Move> = emptyList(), val forms: List<Move> = emptyList(), val rare: List<Move> = emptyList(),
)

/** Si es de un golpe suyo, [on] dice de cuáles. A quien no tiene ninguno le vale con su habilidad. */
@Serializable
data class Special(val type: SpecialType, val value: Double = 1.0, val on: List<String> = emptyList())

/**
 * Se puede aprender cuando se sabe alguno de [requires]. Los [effects] son fracciones que se suman: 0.06 es un 6 % más. En [text],
 * `{RAGE}` es el valor de ese efecto en tanto por ciento, y `{#QUIVER}`, tal cual. Si [isSeen], se dibuja en quien lo lleva. Los de [isOffhand] ocupan la otra mano:
 * con un arma a dos manos no hacen lo suyo, y a cambio esa arma pega más.
 */
@Serializable
data class Talent(
    val id: String,
    val name: String,
    val text: String? = null,
    val requires: List<String> = emptyList(),
    val effects: Map<Stat, Double> = emptyMap(),
    val specials: List<Special> = emptyList(),
    /** Lo que ayudan sus [specials], para cuando elige el héroe: 0.06 es como pegar un 6 % más. */
    val worth: Double = 0.0,
    val isSeen: Boolean = false,
    val isOffhand: Boolean = false,
)

/** Una zona del mapa de talentos, que es también una clase. Sus armas pegan según [main] y, si la tiene, [second]. [weapons] va de peor a mejor, y [metal] dice cuáles son de metal. */
@Serializable
data class Region(
    val id: String,
    val name: String,
    /** El nombre de su heroína. */
    val heroine: String,
    val text: String,
    val style: Style,
    val weight: Weight,
    val main: Attribute,
    val weapons: List<String>,
    /** Qué es cada una de [weapons]. */
    val kinds: List<WeaponKind>,
    val metal: List<Int> = emptyList(),
    val talents: List<Talent>,
    val second: Attribute? = null,
    /** Sus armas disparan flechas. */
    val arrows: Boolean = false,
) {
    fun title(figure: Figure) = if (figure == Figure.HEROINE) heroine else name

    /** La mejor de sus armas de nivel [level] o menos que sea de metal, o que no lo sea. null si no hay ninguna. */
    fun weaponLevel(level: Int, isMetal: Boolean): Int? {
        val top = min(level / LEVELS_PER_WEAPON, weapons.lastIndex)
        val pick = (top downTo 0).firstOrNull { (it in metal) == isMetal } ?: return null
        return if (pick == top) level else pick * LEVELS_PER_WEAPON + LEVELS_PER_WEAPON - 1
    }

    companion object { const val LEVELS_PER_WEAPON = 10 }
}

@Serializable
data class Monster(val name: String, val sprite: String, val style: Style, val hp: Double = 1.0, val attack: Double = 1.0, val defense: Double = 1.0)

@Serializable
data class Zone(
    val id: String,
    val name: String,
    val intro: String,
    val outro: String,
    val sky: String,
    val ground: String,
    val monsters: List<Monster>,
    val boss: Monster,
    /** El nombre que recibe el jefe cuando se levanta y sigue a quien lo venció. */
    val captain: String,
    val familiar: String? = null,
)

/** [perLevel] se suma al multiplicador base (1.0) por cada nivel del familiar. */
@Serializable
data class Familiar(val id: String, val name: String, val text: String, val stat: Stat, val perLevel: Double)

/**
 * [perLevel] se suma por nivel; en DAILY_ENERGY y PROVISIONS es cantidad al día, en el resto fracción del multiplicador.
 * Si tiene [trade], puede trabajar alguien dentro. No se construye hasta llegar por primera vez a [stage].
 * De [orders], el primero es lo que hace si nadie dice nada. De uno [secret] no se dice nada hasta descubrirlo: lo que lo nombra va en
 * [later], frases que se añaden al descubrir el edificio de su clave, o lleva `needs`, el edificio sin el que no se enseña.
 */
@Serializable
data class Building(
    val id: String, val name: String, val text: String, val stat: Stat? = null, val perLevel: Double = 0.0, val trade: Trade? = null, val stage: Int = 0,
    val orders: List<Order> = emptyList(), val secret: Boolean = false, val later: Map<String, String> = emptyMap(),
)

/** Una profesión: lo que recoge con cada jornada de trabajo y lo que sabe hacer con lo que hay en el almacén. */
@Serializable
data class Trade(
    val name: String, val text: String, val gathers: Map<String, Double> = emptyMap(), val recipes: List<Recipe> = emptyList(),
    val later: Map<String, String> = emptyMap(),
)

@Serializable
enum class Product { ARMOR, WEAPON, AMULET, MEAL, POTION, ARROWS, ENCHANT }

/** Con [work] de trabajo y los materiales de [cost] sale una pieza. [weight] es para la ropa. De las armas, las de [metal] o las demás. */
@Serializable
data class Recipe(val makes: Product, val work: Double, val cost: Map<String, Double>, val weight: Weight? = null, val metal: Boolean = false)

/**
 * Un encargo: a qué se dedica primero un edificio. Cambia en qué se va el trabajo, nunca cuánto hay. [gathers] sustituye a lo que
 * se recoge, [makes] y [slot] dicen qué pieza va antes, [sells] trabaja solo para vender y [oneByOne] va con una maldición cada vez.
 */
@Serializable
data class Order(
    val id: String, val name: String, val text: String = "", val gathers: Map<String, Double> = emptyMap(), val makes: Product? = null, val slot: Slot? = null,
    val saves: Saving? = null, val sells: Boolean = false, val oneByOne: Boolean = false,
    val needs: String? = null, val later: Map<String, String> = emptyMap(),
)

/** Mientras haya alguien trabajando en [building], los demás solo gastan [material] si sobra. */
@Serializable
data class Saving(val material: String, val building: String)

@Serializable
data class Material(val id: String, val name: String, val needs: String? = null)

/** Alguien que puede llegar al poblado si hay un edificio sin nadie. Aprende más deprisa la profesión de [home], un edificio. */
@Serializable
data class Neighbor(val id: String, val name: String, val text: String, val home: String)

/**
 * Un oficio, que sube con las etiquetas de tareas que se le asignen. Si tiene [metric], lo hecho cuenta como esa medida del día;
 * si tiene [per], cada tantas unidades de esa medida valen por una vez, venga de una etiqueta o de donde sea;
 * si tiene [stat], cada nivel suma [perLevel]. [hints] son comienzos de palabra, en minúsculas y sin
 * tildes, para asignar una etiqueta sin preguntar. Van los de los dos idiomas juntos.
 */
@Serializable
data class Craft(
    val id: String,
    val name: String,
    val text: String,
    val hints: List<String> = emptyList(),
    val metric: Metric? = null,
    val per: Double = 0.0,
    val stat: Stat? = null,
    val perLevel: Double = 0.0,
)

/**
 * Alguien que se une al llegar por primera vez a [stage] y pelea al lado del héroe: pega [blow] veces su ataque cada turno,
 * algo más con cada nivel, y suma [perLevel] a [stat]. Va aparte del familiar.
 */
@Serializable
data class Ally(val id: String, val name: String, val text: String, val stage: Int, val blow: Double, val stat: Stat, val perLevel: Double)

@Serializable
enum class MissionKind {
    DAILY,

    /** Algo que hacía y lleva una semana sin hacer. */
    AGAIN,

    /** Moverse varios días seguidos. */
    STREAK,

    /** Acabar las tareas del día de [Mission.levels]. */
    TASKS,
}

/** Un reto del día. En pantalla se llama así: «encargo» es lo que se pide a un edificio. */
@Serializable
data class Mission(
    val id: String, val text: String, val gold: Int, val iron: Int,
    val kind: MissionKind = MissionKind.DAILY, val metric: Metric? = null, val target: Double = 0.0, val levels: List<String> = emptyList(),
)

@Serializable
data class Rarity(val name: String, val multiplier: Double, val weight: Double, val iron: Int)

@Serializable
data class Rules(
    val minutesPerFight: Int,
    val stagesPerZone: Int,
    val checkpointEvery: Int,
    val restMinutes: Int,
    val healBetweenFights: Double,
    val energyPerFight: Double,
    /** Con la que sale de casa, y la que tiene cada día sin que nadie ande. */
    val startEnergy: Double,
    val baseDailyEnergy: Double,
    val energyDaysStored: Double,
    val energyDaysBack: Int,
    val initialHistoryDays: Int,
    val maxOfflineDays: Int,
    val attributeCurveBase: Double,
    val attributeCurvePower: Double,
    /** Experiencia de cada combate ganado: la fija, lo que suma cada etapa y por cuánto se multiplica la de un jefe. */
    val xpBase: Double,
    val xpPerStage: Double,
    val xpBoss: Double,
    val levelCurveBase: Double,
    val levelCurvePower: Double,
    /** Lo que se aprende de una zona, y lo que aprende el familiar, con cada victoria. */
    val practicePerWin: Double,
    /** La parte de esos puntos que se gana un día sin el hábito de la zona. */
    val practiceIdle: Double,
    /** Victorias que cuesta el primer talento de una zona nueva. */
    val firstTalentWins: Int,
    /** Cuánto cuentan las stats en el daño de una clase de una sola stat y en el de una de dos. */
    val purePower: Double,
    val mixedPower: Double,
    val stepsPerEnergy: Double,
    val stepsCap: Double,
    val sleep: List<SleepPoint>,
    /** Un día completo de movimiento para el poblado, si no crece con tareas. Basta con uno. */
    val activeDay: Map<Metric, Double>,
    /** Con cuánto se da por hecho un hábito el día que no es un reto. */
    val habitDone: Map<Metric, Double>,
    /** Lo que hace falta para que un día cuente como moverse: los pasos o los minutos. */
    val movedSteps: Double,
    val movedMinutes: Double,
    /** Probabilidad de que se levante un vencido que no es jefe, y el golpe extra que da cada uno y cada capitán. */
    val raiseChance: Double,
    val raisedBlow: Double,
    val captainBlow: Double,
    /** Lo que mejoran las técnicas con cada libro de más, cuando ya se saben todas. */
    val techniqueRank: Double,
    val monsterHp: Double,
    val monsterAttack: Double,
    val monsterDefense: Double,
    val monsterGrowth: Double,
    val bossHp: Double,
    val bossAttack: Double,
    /** Días sin llegar más lejos para darle un consejo a la persona, y pasos al día por debajo de los que lo primero es andar. */
    val stuckDays: Int,
    val fewSteps: Double,
    /** Probabilidad de que llegue alguien al poblado con cada victoria si hay un edificio libre, y lo que sube con cada una que pasa sin nadie. */
    val arrivalChance: Double,
    val arrivalGrowth: Double,
    val temperBonus: Double,
    val dropChance: Double,
    val dungeonMaxFloors: Int,
    val dungeonHeal: Double,
    val buildingCost: Double,
    val buildingMaxLevel: Int,
    val villageFromActivity: Double,
    val regionCurveBase: Double,
    val regionCurvePower: Double,
    /** Reinicios de zona que puede guardar. */
    val maxResets: Int,
    val talentSlots: Int,
    val heroLevelsPerSlot: Int,
    val maxTalentSlots: Int,
    val masteryFrom: Int,
    val mastery: Double,
    val styleAdvantage: Double,
    val hybridFrom: Int,
    val hybridBonus: Double,
    /** Hasta qué parte del nivel del héroe tienen que llegar las stats de un arma para manejarla bien, y para sacarle más. */
    val affinityFrom: Double,
    val affinityHigh: Double,
    /** Por lo que se multiplica su golpe si no llegan, y si van sobradas. */
    val affinityLoss: Double,
    val affinityGain: Double,
    /** Lo que pega de más un arma a dos manos con un talento de la otra mano. */
    val twoHandGain: Double,
    val spellEvery: Int,
    val spellSlots: Int,
    val maxSpellSlots: Int,
    val pagesPerDayCap: Double,
    /** Fuerza del hechizo de un libro largo. Uno muy corto da la mitad. */
    val bookSpells: Map<SpellEffect, Double>,
    val bookSpellFullPages: Double,
    val craftCurveBase: Double,
    val craftCurvePower: Double,
    /** Parte del botín que sale sin identificar. */
    val unknownChance: Double,
    val unknownMax: Int,
    /** Tandas de diez minutos para identificar, según la rareza. */
    val appraisalWork: List<Double>,
    /** Lo que se avanza por tanda sin haber leído nada, y lo que suman cada libro terminado y cada nivel de tasación. */
    val appraisalPace: Double,
    val appraisalPerBook: Double,
    val appraisalPerSkill: Double,
    val blessedChance: Double,
    val cursedChance: Double,
    val blessedPower: Double,
    val cursedPower: Double,
    /** Días que tarda en irse una maldición, que baja con cada nivel del altar. Sin altar no se va. */
    val curseDays: Double,
    /** Probabilidad de que lo maldito se le pegue al estudiarlo, y lo que baja con cada nivel de tasación y cada libro. */
    val curseSticks: Double,
    val curseSticksPerSkill: Double,
    val curseSticksPerBook: Double,
    /** Páginas que hacen un libro si solo se cuentan por etiquetas, sin saber de qué libro son. */
    val looseBookPages: Double,
    /** Cada cuántos días se puede apuntar un libro a mano. */
    val daysPerHandBook: Int,
    val booksPerSpellSlot: Int,
    /** Energía que da cada provisión, y cuántas caben sin huerto y por cada nivel del huerto. */
    val provisionEnergy: Double,
    val provisionBag: Int,
    val provisionBagPerLevel: Int,
    val trapChance: Double,
    /** Parte de la vida que quita una trampa. Nunca tumba al héroe. */
    val trapDamage: Double,
    val secretChance: Double,
    val allyCurveBase: Double,
    val allyCurvePower: Double,
    val allyBlowPerLevel: Double,
    /** Trabajo de cada día aunque el poblado no crezca. Lo que crece se suma. */
    val dailyWork: Double,
    val tradeCurveBase: Double,
    val tradeCurvePower: Double,
    /** Cuánto más cunde el trabajo con cada nivel de la profesión y del edificio, y cuánto más se aprende con la de uno. */
    val workPerLevel: Double,
    val workPerBuilding: Double,
    val vocation: Double,
    val storeMax: Double,
    /** Nivel de objeto que sabe hacer alguien que empieza, y lo que sube con cada nivel suyo. */
    val madeLevelBase: Int,
    val madeLevelPerLevel: Int,
    val levelsPerRarity: Int,
    val luckyPiece: Double,
    val potionsMax: Int,
    val potionBelow: Double,
    val potionHeal: Double,
    /** Flechas especiales de cada día si nadie las hace, y lo que mejora cada tanda, hasta dónde sepa quien las hace. */
    val rareArrows: Int,
    val arrowBonus: Double,
    val arrowsBest: Int,
    /** Lo que suma cada libro con el talento que los usa, y con cuántos se da por hecho: quien no lee cuenta como si llevara [libraryBase]. */
    val libraryBase: Int,
    val libraryMost: Int,
    /** Sube cuando cambian los talentos: cada zona se puede repartir otra vez gratis. */
    val talentEdition: Int,
    val enchantBonus: Double,
    val enchantMax: Int,
    /** Parte de la ropa que se encuentra que es del peso que lleva el héroe. El resto, de cualquiera. */
    val ownWeightChance: Double,
)

@Serializable
data class Content(
    val rules: Rules,
    val conversions: List<Conversion>,
    val resources: List<Resource>,
    val heroes: List<HeroType>,
    val regions: List<Region>,
    val zones: List<Zone>,
    val familiars: List<Familiar>,
    val buildings: List<Building>,
    val missions: List<Mission>,
    val rarities: List<Rarity>,
    val gearNames: Map<Slot, List<String>>,
    val armorNames: Map<Weight, Map<Slot, List<String>>>,
    val armor: Map<Weight, ArmorRule>,
    val arms: Map<Weight, WeaponRule>,
    val materials: List<Material>,
    val neighbors: List<Neighbor>,
    val spells: List<Spell>,
    val crafts: List<Craft>,
    val allies: List<Ally>,
    val traps: List<String>,
    val secrets: List<String>,
    @Transient val language: Language = Language.ES,
) {
    fun hero(id: String) = heroes.firstOrNull { it.id == id } ?: heroes.first()
    /** Lo que sube la stat principal de [r], que es también el hábito de esa zona. */
    fun habit(r: Region): Metric = conversions.first { it.attribute == r.main }.metric
    fun resource(h: HeroType) = resources.first { it.id == h.resource }

    companion object {
        /** El contenido del juego vive en content.json para poder cambiarlo sin tocar el motor. */
        val default: Content by lazy { Json.decodeFromString(serializer(), Translation.resource("/content.json")) }

        private val english by lazy {
            Json.decodeFromJsonElement(serializer(), Translation.translate(Json.parseToJsonElement(Translation.resource("/content.json")))).copy(language = Language.EN)
        }

        fun of(language: Language): Content = if (language == Language.EN) english else default
    }
}
