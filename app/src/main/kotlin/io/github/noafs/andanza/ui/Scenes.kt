package io.github.noafs.andanza.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.core.Content
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.HeroStatus
import kotlin.math.floor
import kotlin.math.sin

private fun hex(s: String) = Color(android.graphics.Color.parseColor(s))

private fun DrawScope.landscape(sky: Color, ground: Color, horizon: Float, seed: Int) {
    drawRect(Brush.verticalGradient(listOf(lerp(sky, Color.Black, 0.25f), lerp(sky, Color.White, 0.18f)), endY = horizon))
    val step = 6.dp.toPx()
    for (layer in 0..1) {
        val color = lerp(ground, sky, 0.6f - layer * 0.3f)
        val rise = size.height * (0.24f - layer * 0.1f)
        var x = 0f
        while (x < size.width) {
            val t = x / size.width * 6.28f
            val h = rise * (0.55f + 0.3f * sin(t * (1.3f + layer) + seed) + 0.15f * sin(t * (3.1f + layer) + seed * 2))
            val top = floor((horizon - h) / step) * step
            drawRect(color, Offset(x, top), Size(step + 1, horizon - top + 1))
            x += step
        }
    }
    drawRect(ground, Offset(0f, horizon), Size(size.width, size.height - horizon))
    drawRect(lerp(ground, Color.White, 0.18f), Offset(0f, horizon), Size(size.width, step / 2))
    val dark = lerp(ground, Color.Black, 0.18f)
    for (i in 0..14) {
        val px = (i * 73 + seed * 31) % 100 / 100f * size.width
        val py = horizon + step + (i * 47 + seed * 17) % 100 / 100f * (size.height - horizon - 2 * step)
        drawRect(dark, Offset(floor(px / step) * step, floor(py / step) * step), Size(step * (1 + i % 3), step / 2))
    }
}

@Composable
fun AdventureScene(engine: Engine, s: GameState, modifier: Modifier = Modifier) {
    val place = engine.place(s.stage)
    val monster = engine.monsterAt(s.stage)
    val fighting = s.status == HeroStatus.FIGHTING
    val beat by rememberInfiniteTransition(label = "escena").animateFloat(
        0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "paso",
    )
    val hero = engine.content.hero(s.heroId).name
    val description = when (s.status) {
        HeroStatus.FIGHTING -> "$hero frente a ${monster.name} en ${place.zone.name}"
        HeroStatus.RESTING -> "$hero se recupera junto al fuego en ${place.zone.name}"
        HeroStatus.CAMPING -> "$hero acampa en ${place.zone.name} a la espera de energía"
    }
    Canvas(modifier.fillMaxWidth().height(210.dp).clipToBounds().semantics { contentDescription = description }) {
        val horizon = size.height * 0.66f
        val sky = hex(place.zone.sky)
        val ground = hex(place.zone.ground)
        landscape(if (fighting) sky else lerp(sky, Palette.ink, 0.55f), if (fighting) ground else lerp(ground, Palette.ink, 0.4f), horizon, place.zone.id.length + s.stage / 10)
        val pixel = floor(5.dp.toPx())
        val feet = size.height * 0.82f
        // Dos fotogramas, como en un juego de píxeles.
        val hop = if (beat > 0.5f) pixel else 0f
        val heroSprite = heroSprites[s.heroId] ?: heroSprites.values.first()
        val heroTint = heroTints[s.heroId] ?: heroTints.values.first()
        val heroX = if (fighting) size.width * 0.16f else size.width * 0.28f
        sprite(heroSprite, heroTint, Offset(heroX, feet - heroSprite.height * pixel - if (fighting) hop else 0f), pixel)
        engine.activeFamiliar(s)?.let { f ->
            familiarSprites[f.id]?.let { sprite(it, plainTint, Offset(heroX - it.width * pixel * 0.7f, feet - it.height * pixel * 0.7f + pixel * 2), pixel * 0.7f, flip = true) }
        }
        if (fighting) {
            val m = monsterSprites[monster.sprite] ?: monsterSprites.values.first()
            val scale = if (place.isBoss) pixel * 1.4f else pixel
            sprite(m, monsterTints[(s.stage / 10 + s.stage % 10) % monsterTints.size], Offset(size.width * 0.84f - m.width * scale, feet - m.height * scale - (pixel - hop)), scale)
        } else {
            drawCircle(Palette.ochre, pixel * (13 + beat * 2), Offset(size.width * 0.64f, feet - pixel * 3), alpha = 0.16f)
            sprite(campfire, plainTint, Offset(size.width * 0.64f - 4 * pixel, feet - 7 * pixel), pixel, flip = beat > 0.5f)
        }
    }
}

/** El poblado: cada edificio aparece al construirlo y crece un poco con los niveles. */
@Composable
fun VillageScene(content: Content, s: GameState, modifier: Modifier = Modifier) {
    val built = content.buildings.filter { (s.village.levels[it.id] ?: 0) > 0 }
    val description = if (built.isEmpty()) "Un claro vacío" else "Poblado con " + built.joinToString { it.name.lowercase() }
    Canvas(modifier.fillMaxWidth().height(230.dp).semantics { contentDescription = description }) {
        landscape(Color(0xFFA9CBD0), Color(0xFF6C9455), size.height * 0.38f, 3)
        val columns = 3
        content.buildings.forEachIndexed { i, b ->
            val level = s.village.levels[b.id] ?: 0
            val cx = size.width * (0.18f + 0.32f * (i % columns))
            val bottom = size.height * if (i < columns) 0.60f else 0.95f
            val art = buildingSprites[b.id] ?: return@forEachIndexed
            val pixel = 3.dp.toPx() * (1f + level * 0.045f)
            if (level > 0) {
                sprite(art, plainTint, Offset(cx - art.width * pixel / 2, bottom - art.height * pixel), pixel)
            } else {
                val w = 16 * 3.dp.toPx()
                for (k in 0..3) drawRect(Color(0xFF7A5235), Offset(cx - w / 2 + k * w / 3.2f, bottom - 6.dp.toPx()), Size(3.dp.toPx(), 6.dp.toPx()))
            }
        }
    }
}
