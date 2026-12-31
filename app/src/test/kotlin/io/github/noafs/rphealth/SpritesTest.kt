package io.github.noafs.rphealth

import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.WeaponKind
import io.github.noafs.rphealth.ui.Outfit
import io.github.noafs.rphealth.ui.allySprites
import io.github.noafs.rphealth.ui.allyTints
import io.github.noafs.rphealth.ui.dressed
import io.github.noafs.rphealth.ui.drawnWith
import io.github.noafs.rphealth.ui.familiarSprites
import io.github.noafs.rphealth.ui.figureSprites
import io.github.noafs.rphealth.ui.formSprites
import io.github.noafs.rphealth.ui.garmentIds
import io.github.noafs.rphealth.ui.heroSprites
import io.github.noafs.rphealth.ui.heroTints
import io.github.noafs.rphealth.ui.heroineSprites
import io.github.noafs.rphealth.ui.monsterSprites
import io.github.noafs.rphealth.ui.seated
import io.github.noafs.rphealth.ui.weaponSprites
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SpritesTest {
    private val content = Content.default

    @Test
    fun `todo lo que sale en el camino tiene dibujo`() {
        assertEquals(emptySet<String>(), content.zones.flatMap { it.monsters + it.boss }.map { it.sprite }.toSet() - monsterSprites.keys)
        assertEquals(emptySet<String>(), content.familiars.map { it.id }.toSet() - familiarSprites.keys)
        assertEquals(emptySet<String>(), content.allies.map { it.id }.toSet() - allySprites.keys.intersect(allyTints.keys))
        assertEquals(emptySet<String>(), content.heroes.map { it.id }.toSet() - heroSprites.keys.intersect(heroTints.keys))
        assertEquals(content.heroes.flatMap { it.forms }.map { it.id }.toSet(), formSprites.keys)
        assertEquals(WeaponKind.entries.toSet(), weaponSprites.keys)
        assertEquals("ninguno se repite", weaponSprites.size, weaponSprites.values.map { it.rows.toList() }.toSet().size)
    }

    private val figures = content.heroes.flatMap { h -> Figure.entries.map { Outfit(h.id, it) } }
    private fun rows(look: Outfit) = dressed(look).sprite.rows.toList()

    @Test
    fun `cada heroe tiene su heroina, del mismo tamano`() {
        assertEquals(heroSprites.keys, heroineSprites.keys)
        for ((id, art) in heroSprites.toList() + heroineSprites.toList()) assertEquals(id, listOf(24) + List(24) { 20 }, listOf(art.height) + art.rows.map { it.length })
        for (look in figures) assertEquals(figureSprites(look.figure).getValue(look.heroId).rows.toList(), rows(look))
    }

    @Test
    fun `cada talento que se ve cambia el dibujo de cualquiera, lleve el arma que lleve`() {
        assertEquals(content.regions.flatMap { it.talents }.filter { it.isSeen }.map { it.id }.toSet(), garmentIds)
        for (look in figures) for (kind in WeaponKind.entries + null) {
            val plain = rows(look.copy(weapon = kind))
            assertEquals("$look $kind", emptyList<String>(), garmentIds.filter { rows(look.copy(weapon = kind, seen = listOf(it))) == plain })
        }
    }

    @Test
    fun `cada arma se ve distinta en la mano, y con la suya no cambia`() {
        for (look in figures) {
            val all = WeaponKind.entries.associateWith { rows(look.copy(weapon = it)) }
            // La gran hacha, el hacha y las demás se distinguen todas entre sí, en cualquiera.
            assertEquals("$look", all.size, all.values.toSet().size)
            drawnWith[look.heroId]?.let { assertEquals(rows(look), all.getValue(it)) }
            assertNotEquals(rows(look), seated(look).sprite.rows.toList())
        }
    }

    @Test
    fun `de dos cosas en el mismo sitio se ve la primera`() {
        fun worn(vararg ids: String) = rows(Outfit("filo", seen = ids.toList()))
        assertEquals(worn("barbaro-1"), worn("barbaro-1", "arquero-8"))
        assertEquals(worn("arquero-8"), worn("arquero-8", "barbaro-1"))
    }
}
