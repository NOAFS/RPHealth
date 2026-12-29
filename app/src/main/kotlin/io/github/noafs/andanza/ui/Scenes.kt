package io.github.noafs.andanza.ui

import io.github.noafs.andanza.tr
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.noafs.andanza.core.SpellEffect
import io.github.noafs.andanza.core.Style
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** Los colores del contenido, más vivos. */
private fun hex(s: String): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.parseColor(s), hsv)
    return Color.hsv(hsv[0], (hsv[1] * 1.7f).coerceAtMost(0.8f), hsv[2])
}

/** No cambian con el tema: un paisaje de noche lo es también en el claro. */
private val night = Color(0xFF0C0C18)
private val ember = Color(0xFFF8B800)

/** El mismo tamaño de píxel para todo lo que hay en una escena. */
private fun DrawScope.scenePixel() = floor(4.dp.toPx())

/** [walked] es lo andado, en píxeles de la escena: lo lejano se mueve menos. */
private fun DrawScope.landscape(sky: Color, ground: Color, horizon: Float, seed: Int, walked: Int = 0) {
    val step = scenePixel()
    // El cielo va en franjas planas, y entre franja y franja hay un tramado de puntos.
    val bands = 4
    fun band(i: Int) = lerp(lerp(sky, Color.Black, 0.35f), lerp(sky, Color.White, 0.2f), i / (bands - 1f))
    val tall = floor(horizon / bands / step) * step
    for (i in 0 until bands) {
        val top = i * tall
        drawRect(band(i), Offset(0f, top), Size(size.width, if (i == bands - 1) horizon - top + 1 else tall + 1))
        if (i == 0) continue
        for (row in 0..1) {
            var x = row * step
            while (x < size.width) {
                drawRect(band(i - 1), Offset(x, top + row * 2 * step), Size(step, step))
                x += step * 2 * (row + 1)
            }
        }
    }
    for (layer in 0..1) {
        val color = lerp(ground, sky, 0.6f - layer * 0.3f)
        val rise = size.height * (0.24f - layer * 0.1f)
        var x = 0f
        val gone = (walked * (0.25f + 0.25f * layer)).toInt() * step
        while (x < size.width) {
            val t = (x + gone) / size.width * 6.28f
            val h = rise * (0.55f + 0.3f * sin(t * (1.3f + layer) + seed) + 0.15f * sin(t * (3.1f + layer) + seed * 2))
            val top = floor((horizon - h) / step) * step
            drawRect(color, Offset(x, top), Size(step + 1, horizon - top + 1))
            x += step
        }
    }
    drawRect(ground, Offset(0f, horizon), Size(size.width, size.height - horizon))
    drawRect(lerp(ground, Color.White, 0.18f), Offset(0f, horizon), Size(size.width, step))
    val dark = lerp(ground, Color.Black, 0.18f)
    for (i in 0..14) {
        val px = ((i * 73 + seed * 31) % 100 / 100f * size.width - walked * step).mod(size.width)
        val py = horizon + step + (i * 47 + seed * 17) % 100 / 100f * (size.height - horizon - 2 * step)
        drawRect(dark, Offset(floor(px / step) * step, floor(py / step) * step), Size(step * (1 + i % 3), step))
    }
}

/** Va y vuelve entre 0 y 1. */
@Composable
private fun beat(): Float {
    val beat by rememberInfiniteTransition(label = "escena").animateFloat(
        0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "paso",
    )
    return beat
}

/** Lo andado, que solo sube mientras [moving]: al parar o seguir, el paisaje no da saltos. */
@Composable
private fun walked(moving: Boolean): Int {
    var steps by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        val from = steps
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) steps = from + withInfiniteAnimationFrameMillis { ((it - start) / STEP_MILLIS).toInt() }
    }
    return steps
}

private const val STEP_MILLIS = 80

/** El camino. Con [playback], el último combate; si no, el héroe anda hacia el siguiente, acampa o descansa. */
@Composable
fun AdventureScene(engine: Engine, s: GameState, playback: Playback? = null, modifier: Modifier = Modifier) {
    val stage = playback?.fight?.stage ?: s.stage
    val place = engine.place(stage)
    val monster = engine.monsterAt(stage)
    val fighting = playback != null
    val walking = !fighting && s.status == HeroStatus.FIGHTING
    val beat = if (LocalAnimations.current) beat() else 0f
    val moving = walking && LocalAnimations.current
    val walked = walked(moving)
    val hero = s.heroName
    val type = engine.content.hero(s.heroId)
    val heroStyle = engine.talents.region(type.region).style
    val power = resourceColor(type.resource)
    val measurer = rememberTextMeasurer()
    val numbers = MaterialTheme.typography.titleMedium
    val words = MaterialTheme.typography.labelLarge
    val names = remember(playback) { playback?.fight?.turns.orEmpty().mapNotNull { it.cast }.distinct().associateWith { engine.spells.name(s, it).orEmpty() } }
    val effects = remember(playback) { (engine.spells.known(s) + type.skill + type.techniques).associate { it.id to it.effect } }
    val group = listOfNotNull(hero, engine.activeAlly(s)?.let { engine.allyName(s, it).substringBefore(',') }).joinToString(tr(" y ", " and "))
    val description = when {
        fighting -> tr("$group frente a ${monster.name} en ${place.zone.name}", "$group facing ${monster.name} in ${place.zone.name}")
        walking -> tr("$group en camino por ${place.zone.name}", "$group on the road through ${place.zone.name}")
        s.status == HeroStatus.RESTING -> tr("$hero se recupera junto al fuego en ${place.zone.name}", "$hero recovers by the fire in ${place.zone.name}")
        else -> tr("$hero acampa en ${place.zone.name} a la espera de energía", "$hero camps in ${place.zone.name}, waiting for energy")
    }
    val won = tr("¡Victoria!", "Victory!")
    val lost = tr("Derrota", "Defeat")
    val missed = tr("Falla", "Miss")
    // Un arma pesada no golpea todos los turnos.
    val windup = tr("Coge impulso", "Winding up")
    Canvas(modifier.fillMaxWidth().height(210.dp).clipToBounds().inked().semantics { contentDescription = description }) {
        val horizon = floor(size.height * 0.66f / scenePixel()) * scenePixel()
        val sky = hex(place.zone.sky)
        val ground = hex(place.zone.ground)
        // La tinta electrónica deja rastro donde hay mucho negro.
        val dusk = if (Palette.isGray) 0.15f else 0.5f
        val awake = fighting || walking
        landscape(if (awake) sky else lerp(sky, night, dusk), if (awake) ground else lerp(ground, night, dusk), horizon, place.zone.id.length + stage / 10, walked)
        val pixel = scenePixel()
        val feet = size.height * 0.88f
        // Dos fotogramas, como en un juego de píxeles.
        val hop = if (beat > 0.5f) pixel else 0f
        val play = playback?.takeIf { !it.over }
        val phase = play?.phase ?: 0f
        val heroTurn = play != null && !play.enemyHits
        val enemyTurn = play != null && play.enemyHits
        val farewell = playback?.farewell ?: 0f
        val heroFalls = playback != null && playback.over && !playback.fight.won
        val enemyFalls = playback != null && playback.over && playback.fight.won

        val m = monsterSprites[monster.sprite] ?: monsterSprites.values.first()
        val scale = if (place.isBoss) pixel * 2 else pixel
        val monsterX = size.width * (if (place.isBoss) 0.94f else 0.84f) - m.width * scale

        fun Sprite.pace(left: Boolean) = if (moving) stepping(left) else this
        val heroSprite = (heroSprites[s.heroId] ?: heroSprites.values.first()).pace(beat > 0.5f)
        val heroTint = heroTints[s.heroId] ?: heroTints.values.first()
        val ally = engine.activeAlly(s)
        val homeX = if (walking) size.width * (if (ally == null) 0.4f else 0.48f) else if (fighting) size.width * (if (ally == null) 0.2f else 0.36f) else size.width * (if (ally == null) 0.28f else 0.36f)
        val reach = (monsterX - homeX - heroSprite.width * pixel).coerceAtLeast(4 * pixel)
        fun step(x: Float) = floor(x / pixel) * pixel
        val heroStep = if (heroTurn) lunge(phase) * if (heroStyle == Style.MELEE) reach else 2 * pixel else 0f
        val heroX = homeX + step(heroStep)
        val heroTop = feet - heroSprite.height * pixel
        val heroAlpha = if (heroFalls) 1f - farewell else if (enemyTurn) blink(phase, play!!.taken) else 1f
        // Un paso por detrás, el último de los que ha levantado.
        engine.follower(s)?.let { f ->
            monsterSprites[f.sprite]?.let { sprite(it, risenTint, Offset(homeX - 7 * pixel, feet - (it.height + 9) * pixel - if (awake) pixel - hop else 0f), pixel, flip = true, alpha = 0.8f) }
        }
        sprite(heroSprite, heroTint, Offset(heroX, heroTop - (if (awake) hop else 0f) + if (heroFalls) step(farewell * 6 * pixel) else 0f), pixel, alpha = heroAlpha)
        val allySprite = ally?.let { allySprites[it.id] }?.pace(beat <= 0.5f)
        // El aliado salta a contratiempo para que no parezcan uno solo.
        val allyX = homeX - (allySprite?.let { it.width + 1 } ?: 0) * pixel
        if (allySprite != null) sprite(allySprite, allyTints.getValue(ally.id), Offset(allyX + if (heroTurn) step(lunge(phase) * 3 * pixel) else 0f, feet - allySprite.height * pixel - if (awake) pixel - hop else 0f), pixel)
        engine.activeFamiliar(s)?.let { f ->
            familiarSprites[f.id]?.let { sprite(it, plainTint, Offset(allyX - (it.width + 1) * pixel, feet - it.height * pixel + pixel * 2 - if (walking) hop else 0f), pixel, flip = true) }
        }
        if (fighting) {
            val top = feet - m.height * scale
            val monsterStep = if (enemyTurn) lunge(phase) * if (monster.style == Style.MELEE) reach else 2 * pixel else 0f
            val alpha = if (enemyFalls) 1f - farewell else if (heroTurn) blink(phase, play!!.dealt) else 1f
            sprite(
                m, monsterTints[(stage / 10 + stage % 10) % monsterTints.size],
                Offset(monsterX - step(monsterStep), top - (pixel - hop) + if (enemyFalls) step(farewell * 6 * pixel) else 0f), scale, alpha = alpha,
            )
            val heroCenter = Offset(homeX + heroSprite.width * pixel / 2, heroTop + heroSprite.height * pixel / 2)
            val monsterCenter = Offset(monsterX + m.width * scale / 2, top + m.height * scale / 2)
            if (play != null) {
                val cast = play.now.cast
                val effect = effects[cast]
                val above = Offset(heroCenter.x, heroTop - 5 * pixel)
                if (heroTurn) {
                    // La habilidad de quien no hace magia es un golpe suyo, no una bola de luz.
                    val orb = effect == SpellEffect.BOLT && (cast != type.skill.id && type.techniques.none { it.id == cast } || heroStyle == Style.MAGIC)
                    if ((heroStyle != Style.MELEE || orb) && !(play.now.windup && cast == null)) missile(if (orb) Style.MAGIC else heroStyle, if (Palette.isGray) ember else power, heroCenter, monsterCenter, phase, pixel)
                    if (effect != null) aura(effect, if (effect == SpellEffect.WEAKEN) monsterCenter else heroCenter, phase, pixel)
                    if (cast != null) caption(measurer, names[cast].orEmpty(), words, ember, above)
                    if (phase >= Playback.HIT) caption(measurer, if (play.dealt > 0) "−${play.dealt}" else if (play.now.windup) windup else missed, numbers, Color.White, Offset(monsterCenter.x, (top - 2 * pixel).coerceAtLeast(8 * pixel) - (phase - Playback.HIT) * 6 * pixel))
                } else {
                    if (monster.style != Style.MELEE) missile(monster.style, Color(0xFFF87830), monsterCenter, heroCenter, phase, pixel)
                    if (effect == SpellEffect.SHIELD) aura(effect, heroCenter, phase, pixel)
                    // Si se ha curado más de lo que le han quitado, sale en positivo.
                    if (phase >= Playback.HIT) caption(measurer, if (play.taken > 0) "−${play.taken}" else if (play.taken < 0) "+${-play.taken}" else missed, numbers, if (play.taken < 0) Color(0xFF70E048) else Color(0xFFF88868), above - Offset(0f, (phase - Playback.HIT) * 6 * pixel))
                }
            }
            if (enemyFalls || heroFalls) caption(measurer, if (enemyFalls) won else lost, numbers, if (enemyFalls) ember else Color(0xFFF88868), Offset(size.width / 2, size.height * 0.22f))
        } else if (!walking) {
            val fireX = size.width * if (ally == null) 0.64f else 0.76f
            glow(Offset(fireX, feet - pixel * 3), if (beat > 0.5f) 14 else 12, pixel)
            sprite(campfire, plainTint, Offset(fireX - 4 * pixel, feet - 7 * pixel), pixel, flip = beat > 0.5f)
        }
    }
}

/** Resplandor del fuego: puntos alternos dentro de un rombo. */
private fun DrawScope.glow(center: Offset, radius: Int, pixel: Float) {
    for (y in -radius..radius) for (x in -radius..radius) {
        if (abs(x) + abs(y) <= radius && (x + y) % 2 == 0) drawRect(ember, Offset(floor(center.x) + x * pixel, floor(center.y) + y * pixel), Size(pixel, pixel), alpha = 0.35f)
    }
}

/**
 * El poblado: cada edificio enciende un punto por nivel. El que se está haciendo lleva andamio, y el que se termina lo conserva
 * hasta el día siguiente a [today].
 */
@Composable
fun VillageScene(engine: Engine, s: GameState, today: String, modifier: Modifier = Modifier) {
    val content = engine.content
    // Los que aún no se conocen no salen.
    val known = content.buildings.filter { engine.trades.canBuild(s, it) }
    val seen = s.village.levelsSeen(today)
    val built = content.buildings.filter { (seen[it.id] ?: 0) > 0 }
    val inWorks = content.buildings.filter { it.id == engine.nextBuilding(s)?.id && s.village.growth > 0 || (s.village.levels[it.id] ?: 0) > (seen[it.id] ?: 0) }
    val description = listOfNotNull(
        if (built.isEmpty()) tr("Un claro vacío", "An empty clearing") else tr("Poblado con ", "Village with ") + built.joinToString { it.name.lowercase() },
        if (inWorks.isEmpty()) null else tr("En obras: ", "Being built: ") + inWorks.joinToString { it.name.lowercase() },
    ).joinToString(". ")
    val columns = if (known.size > 8) 5 else 4
    val rows = (known.size + columns - 1) / columns
    Canvas(modifier.fillMaxWidth().height(if (columns == 4) 250.dp else (100 + 72 * rows).dp).inked().semantics { contentDescription = description }) {
        landscape(Color(0xFF78C8F0), Color(0xFF58A840), floor((if (columns == 4) size.height * 0.38f else 70.dp.toPx()) / scenePixel()) * scenePixel(), 3)
        known.forEachIndexed { i, b ->
            val level = seen[b.id] ?: 0
            val cx = size.width * if (columns == 4) 0.13f + 0.245f * (i % columns) else 0.1f + 0.2f * (i % columns)
            val bottom = if (columns == 4) size.height * if (i < columns) 0.55f else 0.94f else (110 + 72 * (i / columns)).dp.toPx()
            val art = buildingSprites[b.id] ?: return@forEachIndexed
            val pixel = floor((if (columns == 4) 4 else 3).dp.toPx())
            val corner = Offset(cx - art.width * pixel / 2, bottom - art.height * pixel)
            if (level > 0) {
                for (k in 0 until level) drawRect(ember, Offset(cx + (k - level / 2f) * pixel * 2, bottom + pixel), Size(pixel, pixel))
                sprite(art, buildingTints[b.id] ?: plainTint, corner, pixel)
            } else if (b in inWorks) {
                // Solo la mitad de abajo, que es lo que ya está en pie.
                sprite(art.lower(art.height / 2), buildingTints[b.id] ?: plainTint, corner, pixel)
            } else {
                val w = 16 * 3.dp.toPx()
                for (k in 0..3) drawRect(Color(0xFF7A5235), Offset(cx - w / 2 + k * w / 3.2f, bottom - 6.dp.toPx()), Size(3.dp.toPx(), 6.dp.toPx()))
            }
            if (b in inWorks) sprite(scaffold, plainTint, Offset(cx - scaffold.width * pixel / 2, bottom - scaffold.height * pixel), pixel)
        }
    }
}
