package io.github.noafs.rphealth

import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.ui.allySprites
import io.github.noafs.rphealth.ui.allyTints
import io.github.noafs.rphealth.ui.familiarSprites
import io.github.noafs.rphealth.ui.heroSprites
import io.github.noafs.rphealth.ui.heroTints
import io.github.noafs.rphealth.ui.monsterSprites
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
    }
}
