package io.github.noafs.rphealth

import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.core.WeaponKind
import io.github.noafs.rphealth.ui.allySprites
import io.github.noafs.rphealth.ui.allyTints
import io.github.noafs.rphealth.ui.dressed
import io.github.noafs.rphealth.ui.familiarSprites
import io.github.noafs.rphealth.ui.formSprites
import io.github.noafs.rphealth.ui.garmentIds
import io.github.noafs.rphealth.ui.heroSprites
import io.github.noafs.rphealth.ui.heroTints
import io.github.noafs.rphealth.ui.monsterSprites
import io.github.noafs.rphealth.ui.weaponSprites
import org.junit.Assert.assertEquals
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

    @Test
    fun `cada talento que se ve cambia el dibujo de cualquier heroe`() {
        assertEquals(content.regions.flatMap { it.talents }.filter { it.isSeen }.map { it.id }.toSet(), garmentIds)
        for (hero in content.heroes) {
            val plain = dressed(hero.id, emptyList()).sprite.rows.toList()
            assertEquals(heroSprites.getValue(hero.id).rows.toList(), plain)
            assertEquals(emptyList<String>(), garmentIds.filter { dressed(hero.id, listOf(it)).sprite.rows.toList() == plain })
        }
    }

    @Test
    fun `de dos cosas en el mismo sitio se ve la primera`() {
        fun rows(vararg ids: String) = dressed("filo", ids.toList()).sprite.rows.toList()
        assertEquals(rows("barbaro-1"), rows("barbaro-1", "arquero-8"))
        assertEquals(rows("arquero-8"), rows("arquero-8", "barbaro-1"))
    }
}
