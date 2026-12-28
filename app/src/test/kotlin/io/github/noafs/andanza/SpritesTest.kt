package io.github.noafs.andanza

import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.ui.allySprites
import io.github.noafs.andanza.ui.allyTints
import io.github.noafs.andanza.ui.familiarSprites
import io.github.noafs.andanza.ui.heroSprites
import io.github.noafs.andanza.ui.heroTints
import io.github.noafs.andanza.ui.monsterSprites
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
