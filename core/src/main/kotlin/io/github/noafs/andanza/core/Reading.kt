package io.github.noafs.andanza.core

import kotlin.math.min
import kotlinx.serialization.Serializable

/** Una lectura de un libro tal como la cuenta la fuente. Releerlo es otra lectura, con otro [id]. */
data class BookRead(
    val id: String,
    val bookId: String,
    val title: String,
    /** Páginas del libro, o 0 si no se saben. */
    val pages: Int,
    val read: Double,
    val startedOn: String? = null,
    val finishedOn: String? = null,
    /** Se está leyendo ahora mismo. */
    val isReading: Boolean = false,
)

/** Qué hace un hechizo al lanzarse. value es su fuerza. */
@Serializable
enum class SpellEffect {
    /** Daño de value veces el ataque que ignora la defensa. */
    BOLT,

    /** Recupera value de la vida máxima. */
    HEAL,

    /** El siguiente golpe del enemigo hace value menos. */
    SHIELD,

    /** El enemigo pega value menos hasta el final del combate. */
    WEAKEN,
}

/** Se aprenden por orden, uno con cada libro. [pages] eran las páginas que pedía cada uno hasta la versión 0.9.0. */
@Serializable
data class Spell(val id: String, val name: String, val effect: SpellEffect, val value: Double, val pages: Int = 0)

/** Un grimorio: un libro terminado y el hechizo que enseñó. Sin [spell] es un hechizo propio con el nombre del libro. */
@Serializable
data class BookSpell(val bookId: String, val title: String, val on: String, val effect: SpellEffect, val value: Double, val spell: String? = null)

/** Un libro a medias. */
@Serializable
data class OpenBook(val title: String, val read: Double, val pages: Int)

/** Lo que el juego recuerda de la lectura. */
@Serializable
data class Library(
    /** Día en que se conectó la fuente. Lo leído antes no cuenta. null si no hay ninguna conectada. */
    val since: String? = null,
    val lastDay: String? = null,
    /** Páginas ya vistas de cada lectura. */
    val seen: Map<String, Double> = emptyMap(),
    val pages: Double = 0.0,
    val books: List<BookSpell> = emptyList(),
    /** Hechizos que se aprendieron por páginas, antes de la 0.10.0. */
    val learned: List<String> = emptyList(),
    /** Lo que se está leyendo, según la fuente. */
    val open: List<OpenBook> = emptyList(),
    /** Páginas apuntadas con etiquetas que aún no llegan a un libro. */
    val loose: Double = 0.0,
    /** Hechizos elegidos a mano. Los huecos que falten los llena el héroe. */
    val chosen: List<String> = emptyList(),
)

/** Los hechizos: se aprenden leyendo y los usa cualquier héroe. */
class Spells(private val content: Content) {
    private val rules = content.rules

    /** El grimorio de un libro terminado: el siguiente hechizo de la lista o, si ya los sabe todos, uno propio del libro. */
    fun fromBook(s: GameState, b: BookRead, on: String): BookSpell {
        next(s)?.let { return BookSpell(b.bookId, b.title, on, it.effect, it.value, it.id) }
        val effect = SpellEffect.entries[Math.floorMod(b.bookId.hashCode(), SpellEffect.entries.size)]
        val size = min(1.0, b.pages / rules.bookSpellFullPages)
        return BookSpell(b.bookId, b.title, on, effect, rules.bookSpells.getValue(effect) * (1 + size) / 2)
    }

    /** Los comunes que ya se saben y los propios de cada libro. */
    fun known(s: GameState): List<Spell> {
        val common = s.library.learned.toSet() + s.library.books.mapNotNull { it.spell }
        return content.spells.filter { it.id in common } +
            s.library.books.filter { it.spell == null }.map { Spell(BOOK + it.bookId, content.language("Eco de «${it.title}»", "Echo of “${it.title}”"), it.effect, it.value) }
    }

    /** El que enseñará el próximo libro, o null si ya sabe todos los comunes. */
    fun next(s: GameState): Spell? = known(s).map { it.id }.toSet().let { known -> content.spells.firstOrNull { it.id !in known } }

    /** El grimorio del que salió un hechizo. */
    fun source(s: GameState, spell: Spell): BookSpell? = s.library.books.firstOrNull { it.spell == spell.id }

    fun slots(s: GameState): Int = min(rules.maxSpellSlots, rules.spellSlots + known(s).size / rules.booksPerSpellSlot)

    /** El nombre de algo lanzado en combate, venga de donde venga. */
    fun name(s: GameState, id: String): String? = (content.spells + known(s) + content.heroes.map { it.skill }).firstOrNull { it.id == id }?.name

    /** Los que van al combate: primero lo elegido y después el más fuerte de cada clase. */
    fun active(s: GameState): List<Spell> {
        val known = known(s)
        val slots = slots(s)
        val chosen = s.library.chosen.mapNotNull { id -> known.firstOrNull { it.id == id } }.take(slots)
        val best = (known - chosen.toSet()).sortedByDescending(::strength)
        val varied = best.distinctBy { it.effect }.filter { b -> chosen.none { it.effect == b.effect } }
        return (chosen + varied + (best - varied.toSet())).take(slots)
    }

    /** Fuerza comparable entre clases: 1 es lo que da el libro más largo. */
    private fun strength(spell: Spell) = spell.value / rules.bookSpells.getValue(spell.effect)

    private companion object {
        const val BOOK = "libro-"
    }
}
