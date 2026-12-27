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

/** Se aprende al llegar a [pages] páginas leídas en total. */
@Serializable
data class Spell(val id: String, val name: String, val pages: Int, val effect: SpellEffect, val value: Double)

/** El hechizo especial de un libro terminado. */
@Serializable
data class BookSpell(val bookId: String, val title: String, val on: String, val effect: SpellEffect, val value: Double)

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
    /** Hechizos elegidos a mano. Los huecos que falten los llena el héroe. */
    val chosen: List<String> = emptyList(),
)

/** Los hechizos: se aprenden leyendo y los usa cualquier héroe. */
class Spells(private val content: Content) {
    private val rules = content.rules

    fun fromBook(b: BookRead, on: String): BookSpell {
        val effect = SpellEffect.entries[Math.floorMod(b.bookId.hashCode(), SpellEffect.entries.size)]
        val size = min(1.0, b.pages / rules.bookSpellFullPages)
        return BookSpell(b.bookId, b.title, on, effect, rules.bookSpells.getValue(effect) * (1 + size) / 2)
    }

    /** Los comunes que ya se saben y uno por cada libro terminado. */
    fun known(s: GameState): List<Spell> = content.spells.filter { it.pages <= s.library.pages } +
        s.library.books.map { Spell(BOOK + it.bookId, content.language("Eco de «${it.title}»", "Echo of “${it.title}”"), 0, it.effect, it.value) }

    fun next(s: GameState): Spell? = content.spells.filter { it.pages > s.library.pages }.minByOrNull { it.pages }

    fun slots(s: GameState): Int = min(rules.maxSpellSlots, rules.spellSlots + (s.library.pages / rules.pagesPerSpellSlot).toInt())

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
