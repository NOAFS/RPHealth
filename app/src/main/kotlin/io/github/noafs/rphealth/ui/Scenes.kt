package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.core.SpecialType
import io.github.noafs.rphealth.core.Combat
import io.github.noafs.rphealth.tr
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.noafs.rphealth.core.SpellEffect
import io.github.noafs.rphealth.core.Style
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
import io.github.noafs.rphealth.calm.Breath
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.HeroStatus
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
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
private val healing = Color(0xFF70E048)

private val helping = Color(0xFFA8D8F8)

/** Lo que ocupa un héroe sin nada de más. */
private const val HERO_WIDTH = 20
private const val HERO_HEIGHT = 24

/** Cuándo se lleva la poción a la boca, de 0 a 1. */
private const val SWALLOW = 0.25f

/** El camino. Con [playback], el último combate y cómo se recupera después; si no, el héroe anda hacia el siguiente, acampa o descansa. */
@Composable
fun AdventureScene(engine: Engine, s: GameState, playback: Playback? = null, modifier: Modifier = Modifier) {
    // Solo se rehace al pasar de una parte a otra, no en cada fotograma.
    val isRecovering by remember(playback) { derivedStateOf { playback?.isRecovering == true } }
    val isSipping by remember(playback) { derivedStateOf { playback?.isSipping == true } }
    val isArriving by remember(playback) { derivedStateOf { playback?.isArriving == true } }
    val stage = playback?.fight?.stage?.takeIf { !isRecovering } ?: s.stage
    val place = engine.place(stage)
    val monster = engine.monsterAt(stage)
    val fighting = playback != null && !isRecovering
    val walking = isRecovering || !fighting && s.status == HeroStatus.FIGHTING
    val animated = LocalAnimations.current
    val beat = if (animated) beat() else 0f
    val moving = (walking || isArriving) && animated
    val walked = walked(moving)
    val hero = s.heroName
    val type = engine.content.hero(s.heroId)
    // Cómo ataca lo dice el arma que lleva; la magia de sus hechizos, su clase.
    val weapon = engine.weaponFor(s, monster.style)
    val isMage = engine.talents.region(type.region).style == Style.MAGIC
    val heroStyle = weapon?.let { engine.weaponStyles(it, s).first() } ?: engine.talents.region(type.region).style
    val power = resourceColor(type.resource)
    val measurer = rememberTextMeasurer()
    val numbers = MaterialTheme.typography.titleMedium
    val words = MaterialTheme.typography.labelLarge
    val loadout = engine.loadout(s)
    val look = outfit(engine, s, monster.style)
    val suit = remember(look) { dressed(look) }
    val names = remember(playback) { playback?.fight?.turns.orEmpty().flatMap { listOfNotNull(it.cast, it.form, it.move) }.distinct().associateWith { if (it == Combat.RELOAD) tr("Recarga", "Reload") else engine.spells.name(s, it).orEmpty() } }
    // Lo que sale por un talento lleva su nombre. Desviar también sabe quien no lo tiene.
    val skilled = remember(playback) { loadout.talents.flatMap { t -> t.specials.map { it.type to t.name } }.toMap().let { it + (SpecialType.PARRY to tr("Reparo", "Parry")) } }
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
        val play = playback?.takeIf { !it.over && !isSipping && !isArriving }
        val phase = play?.phase ?: 0f
        val heroTurn = play != null && !play.enemyHits
        val enemyTurn = play != null && play.enemyHits
        val farewell = playback?.farewell ?: 0f
        val heroFalls = playback != null && playback.over && !playback.fight.won
        val enemyFalls = fighting && playback.over && playback.fight.won

        val m = monsterSprites[monster.sprite] ?: monsterSprites.values.first()
        val scale = if (place.isBoss) pixel * 2 else pixel
        val monsterX = size.width * (if (place.isBoss) 0.94f else 0.84f) - m.width * scale

        fun Sprite.pace(left: Boolean) = if (moving) stepping(left) else this
        // Convertido en otra cosa, deja de verse lo que lleva puesto.
        val form = playback?.takeIf { fighting && !isSipping && !isArriving }?.now?.form?.let(formSprites::get)
        val heroSprite = form ?: if (moving) suit.stepping(beat > 0.5f) else suit.sprite
        val heroTint = if (form != null) plainTint else heroTints[s.heroId] ?: heroTints.values.first()
        val ally = engine.activeAlly(s)
        val roadX = size.width * if (ally == null) 0.4f else 0.48f
        val fightX = size.width * if (ally == null) 0.2f else 0.36f
        val homeX = when {
            isSipping -> roadX
            fighting -> roadX + (fightX - roadX) * playback.arrival
            isRecovering -> fightX + (roadX - fightX) * min(1f, playback!!.recovery * 5)
            walking -> roadX
            else -> size.width * if (ally == null) 0.28f else 0.36f
        }
        val reach = (monsterX - homeX - HERO_WIDTH * pixel).coerceAtLeast(4 * pixel)
        fun step(x: Float) = floor(x / pixel) * pixel
        val heroStep = if (heroTurn) lunge(phase) * if (heroStyle == Style.MELEE) reach else 2 * pixel else 0f
        val heroX = homeX + step(heroStep)
        val heroTop = feet - HERO_HEIGHT * pixel
        val heroAlpha = if (heroFalls) 1f - farewell else if (enemyTurn) blink(phase, play!!.taken) else 1f
        // Un paso por detrás, el último de los que ha levantado.
        engine.follower(s)?.let { f ->
            monsterSprites[f.sprite]?.let { sprite(it, risenTint, Offset(homeX - 7 * pixel, feet - (it.height + 9) * pixel - if (awake) pixel - hop else 0f), pixel, flip = true, alpha = 0.8f) }
        }
        val heroAt = Offset(heroX, heroTop - (if (awake && !isSipping) hop else 0f) + if (heroFalls) step(farewell * 6 * pixel) else 0f)
        // Verde, la vida; el recurso, de su color.
        val auras = when {
            isSipping -> listOf(healing).takeIf { playback!!.sip > SWALLOW }
            isRecovering -> listOfNotNull(healing.takeIf { playback!!.heals }, power.takeIf { playback!!.refills }).takeIf { playback!!.recovery < 1f }
            fighting || walking || !animated -> null
            else -> listOf(healing).takeIf { engine.recovered(s) < 1 }
        }
        // Lo que lleva puede salirse de su dibujo de siempre, que empieza en heroAt.
        val drawAt = heroAt + Offset(if (form != null) 0f else -suit.left * pixel, (HERO_HEIGHT - heroSprite.height) * pixel)
        if (auras != null) glowing(heroSprite, auras, drawAt, if (playback != null) (playback.sip + playback.recovery) * 6 % 1 else beat, pixel)
        sprite(heroSprite, heroTint, drawAt, pixel, alpha = heroAlpha)
        if (isSipping) {
            val sip = playback!!.sip
            // Primero la enseña; luego, a la boca.
            if (sip < SWALLOW) sprite(flask, flaskTint, heroAt + Offset(16 * pixel, 9 * pixel), pixel)
            else sprite(sipping[((sip - SWALLOW) / (1 - SWALLOW) * sipping.size).toInt().coerceAtMost(sipping.lastIndex)], flaskTint, heroAt + Offset(12 * pixel, 6 * pixel), pixel)
        }
        if (playback != null && (isSipping && playback.sip > SWALLOW || isRecovering && playback.heals && playback.recovery < 0.5f)) {
            val gained = if (isSipping) playback.fight.potion else playback.healed
            caption(measurer, "+$gained", numbers, healing, Offset(heroX + HERO_WIDTH * pixel / 2, heroTop - 5 * pixel))
        }
        val allySprite = ally?.let { allySprites[it.id] }?.pace(beat <= 0.5f)
        // El aliado salta a contratiempo para que no parezcan uno solo.
        val allyX = homeX - (allySprite?.let { it.width + 1 } ?: 0) * pixel
        if (allySprite != null) sprite(allySprite, allyTints.getValue(ally.id), Offset(allyX + if (heroTurn) step(lunge(phase) * 3 * pixel) else 0f, feet - allySprite.height * pixel - if (awake) pixel - hop else 0f), pixel)
        engine.activeFamiliar(s)?.let { f ->
            familiarSprites[f.id]?.let { sprite(it, plainTint, Offset(allyX - (it.width + 1) * pixel, feet - it.height * pixel + pixel * 2 - if (walking) hop else 0f), pixel, flip = true) }
        }
        if (fighting && !isSipping) {
            val top = feet - m.height * scale
            val monsterStep = if (enemyTurn) lunge(phase) * if (monster.style == Style.MELEE) reach else 2 * pixel else 0f
            val alpha = if (enemyFalls) 1f - farewell else if (heroTurn) blink(phase, play!!.dealt) else 1f
            sprite(
                m, monsterTints[(stage / 10 + stage % 10) % monsterTints.size],
                Offset(monsterX - step(monsterStep) + step((1 - playback.arrival) * (size.width - monsterX)), top - (pixel - hop) + if (enemyFalls) step(farewell * 6 * pixel) else 0f), scale, alpha = alpha,
            )
            val heroCenter = Offset(homeX + HERO_WIDTH * pixel / 2, heroTop + HERO_HEIGHT * pixel / 2)
            val monsterCenter = Offset(monsterX + m.width * scale / 2, top + m.height * scale / 2)
            if (play != null) {
                val cast = play.now.cast
                val effect = effects[cast]
                val above = Offset(heroCenter.x, heroTop - 5 * pixel)
                if (heroTurn) {
                    // La habilidad de quien no hace magia es un golpe suyo, no una bola de luz.
                    val orb = effect == SpellEffect.BOLT && (cast != type.skill.id && type.techniques.none { it.id == cast } || isMage)
                    if ((heroStyle != Style.MELEE || orb) && !(play.now.windup && cast == null) && cast != Combat.RELOAD) missile(if (orb) Style.MAGIC else heroStyle, if (Palette.isGray) ember else power, heroCenter, monsterCenter, phase, pixel)
                    if (effect != null) aura(effect, if (effect == SpellEffect.WEAKEN) monsterCenter else heroCenter, phase, pixel)
                    val what = cast ?: play.now.form ?: play.now.move
                    if (what != null) caption(measurer, names[what].orEmpty(), words, if (cast != null) ember else Color.White, above)
                    play.now.helped.firstNotNullOfOrNull(skilled::get)?.let { caption(measurer, it, words, helping, above - Offset(0f, 9 * pixel)) }
                    if (phase >= Playback.HIT) caption(measurer, if (play.dealt > 0) "−${play.dealt}" else if (cast == Combat.RELOAD) "" else if (play.now.windup) windup else missed, numbers, Color.White, Offset(monsterCenter.x, (top - 2 * pixel).coerceAtLeast(8 * pixel) - (phase - Playback.HIT) * 6 * pixel))
                } else {
                    if (monster.style != Style.MELEE) missile(monster.style, Color(0xFFF87830), monsterCenter, heroCenter, phase, pixel)
                    if (effect == SpellEffect.SHIELD) aura(effect, heroCenter, phase, pixel)
                    val guard = play.now.guard?.let(skilled::get)
                    if (guard != null) caption(measurer, guard, words, helping, above)
                    // Si se ha curado más de lo que le han quitado, sale en positivo.
                    if (phase >= Playback.HIT) caption(measurer, if (play.taken > 0) "−${play.taken}" else if (play.taken < 0) "+${-play.taken}" else if (guard != null) "" else missed, numbers, if (play.taken < 0) Color(0xFF70E048) else Color(0xFFF88868), above - Offset(0f, (if (guard != null) 9 * pixel else 0f) + (phase - Playback.HIT) * 6 * pixel))
                }
            }
            if (enemyFalls || heroFalls) caption(measurer, if (enemyFalls) won else lost, numbers, if (enemyFalls) ember else Color(0xFFF88868), Offset(size.width / 2, size.height * 0.22f))
        } else if (!walking && !isSipping) {
            val fireX = size.width * if (ally == null) 0.64f else 0.76f
            glow(Offset(fireX, feet - pixel * 3), if (beat > 0.5f) 14 else 12, pixel)
            sprite(campfire, plainTint, Offset(fireX - 4 * pixel, feet - 7 * pixel), pixel, flip = beat > 0.5f)
        }
    }
}

/** Lo que dura cada postura de las llamas que guían la respiración. */
const val FLAME_MILLIS = 125L

/** De noche, sentado ante la hoguera. Con [gone], los milisegundos que lleva, un corro de llamas guía la respiración. */
@Composable
fun CalmScene(engine: Engine, s: GameState, gone: Long? = null, modifier: Modifier = Modifier) {
    val place = engine.place(s.stage)
    val beat = if (gone == null && LocalAnimations.current) beat() else 0f
    val look = outfit(engine, s, engine.monsterAt(s.stage).style)
    val suit = remember(look) { seated(look) }
    val power = resourceColor(engine.content.hero(s.heroId).resource, darkInks)
    val description = tr("${s.heroName} medita junto al fuego en ${place.zone.name}", "${s.heroName} meditates by the fire in ${place.zone.name}")
    Canvas(modifier.fillMaxWidth().height(if (gone == null) 210.dp else 240.dp).clipToBounds().inked().semantics { contentDescription = description }) {
        val pixel = scenePixel()
        val dusk = if (Palette.isGray) 0.15f else 0.5f
        landscape(lerp(hex(place.zone.sky), night, dusk), lerp(hex(place.zone.ground), night, dusk), floor(size.height * (if (gone == null) 0.66f else 0.56f) / pixel) * pixel, place.zone.id.length + s.stage / 10)
        val feet = size.height * if (gone == null) 0.88f else 0.67f
        val fireX = size.width * if (gone == null) 0.62f else 0.66f
        if (gone == null) {
            glow(Offset(fireX, feet - pixel * 3), if (beat > 0.5f) 14 else 12, pixel)
            sprite(campfire, plainTint, Offset(fireX - 4 * pixel, feet - 7 * pixel), pixel, flip = beat > 0.5f)
        } else ring(gone, Offset(fireX, feet), power)
        sprite(suit.sprite, heroTints[s.heroId] ?: heroTints.values.first(), Offset(size.width * (if (gone == null) 0.3f else 0.08f) - suit.left * pixel, feet - suit.sprite.height * pixel), pixel)
    }
}

private const val FLAMES = 12
private val fireBody = Color(0xFFE8862E)
private val fireHeart = Color(0xFFFFD75E)

/** Doce llamas alrededor del fuego: se encienden una a una al tomar el aire y se apagan al soltarlo. El fuego no cambia más que en las puntas. */
private fun DrawScope.ring(gone: Long, base: Offset, power: Color) {
    val frame = (gone / FLAME_MILLIS / 2).toInt()
    val color = if (Breath.isInhaling(gone)) darkInks.clay else power
    val pixel = floor(3.dp.toPx())
    val lit = ceil(Breath.fullness(gone) * FLAMES - 0.001f).toInt()
    val radius = 84.dp.toPx()
    val center = Offset(base.x, base.y - 24.dp.toPx())
    for (i in 0 until FLAMES) {
        val turn = i * 2 * PI / FLAMES - PI / 2
        val at = Offset(center.x + radius * cos(turn).toFloat(), center.y + radius * sin(turn).toFloat() + 3 * pixel)
        if (i >= lit) { drawRect(darkInks.line, Offset(floor(at.x - 1.5f * pixel), floor(at.y - pixel)), Size(3 * pixel, pixel)); continue }
        // La última en encenderse salta más que las otras, que se turnan.
        val hop = if (i == lit - 1) (if (frame % 2 == 1) 2 else 1) else if ((frame + i) % 3 == 0) 1 else 0
        sprite(breathFlame, Tint(color, color, fireHeart), Offset(floor(at.x - 2.5f * pixel), floor(at.y - (6 + hop) * pixel)), pixel, flip = (frame + i) % 2 == 1)
    }
    val large = floor(6.dp.toPx())
    sprite(breathFire, Tint(color, fireBody, fireHeart), Offset(floor(base.x - 4.5f * large), base.y - 10 * large), large, flip = frame % 2 == 1)
    drawRect(Color(0xFF603008), Offset(floor(base.x - 4.5f * large), base.y), Size(9 * large, large))
}

/** Resplandor del fuego: puntos alternos dentro de un rombo. */
private fun DrawScope.glow(center: Offset, radius: Int, pixel: Float) {
    for (y in -radius..radius) for (x in -radius..radius) {
        if (abs(x) + abs(y) <= radius && (x + y) % 2 == 0) drawRect(ember, Offset(floor(center.x) + x * pixel, floor(center.y) + y * pixel), Size(pixel, pixel), alpha = 0.35f)
    }
}
