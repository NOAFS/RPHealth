package io.github.noafs.rphealth.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.HeroStatus
import io.github.noafs.rphealth.core.Replay
import io.github.noafs.rphealth.core.Resource
import io.github.noafs.rphealth.core.SpellEffect
import io.github.noafs.rphealth.core.Style
import io.github.noafs.rphealth.core.Turn
import androidx.compose.runtime.snapshotFlow
import io.github.noafs.rphealth.sound.Effect
import io.github.noafs.rphealth.tr
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * El último combate, que se está volviendo a ver. [clock] cuenta turnos: por debajo de cero, el héroe bebe si le hizo falta y
 * llega el enemigo; al pasar del último turno, cae el que pierde y, si ha ganado, el héroe se recupera andando hasta tener
 * [heroAfter] de vida y [powerAfter] de su recurso.
 */
class Playback(val fight: Replay, private val heroAfter: Int, private val powerAfter: Int, private val clock: () -> Float) {
    private val last get() = fight.turns.last()
    val start get() = if (fight.potion > 0) -ARRIVAL - SIP else -ARRIVAL
    val isSipping get() = clock() < -ARRIVAL
    val isArriving get() = clock() in -ARRIVAL..<0f
    val isRecovering get() = fight.won && clock() >= fight.turns.size + FAREWELL

    /** Con el enemigo delante. */
    val isFacing get() = !isSipping && !isRecovering

    /** De 0 a 1 en cada parte. */
    val sip get() = ((clock() - start) / SIP).coerceIn(0f, 1f)
    val arrival get() = (clock() / ARRIVAL + 1).coerceIn(0f, 1f)
    val recovery get() = ((clock() - fight.turns.size - FAREWELL) / RECOVERY).coerceIn(0f, 1f)
    val healed get() = heroAfter - last.hero
    val heals get() = healed > 0
    val refills get() = powerAfter > last.power

    val over get() = clock() >= fight.turns.size
    val turn get() = clock().toInt().coerceIn(0, fight.turns.lastIndex)

    /** Cada turno tiene dos mitades: pega el héroe y pega el enemigo. */
    val enemyHits get() = over || clock() >= 0 && clock() % 1 >= 0.5f

    /** De 0 a 1 dentro de la mitad. */
    val phase get() = if (over) 1f else if (clock() < 0) 0f else clock() % 0.5f * 2

    /** De 0 a 1 mientras se retira el que pierde. */
    val farewell get() = ((clock() - fight.turns.size) / FAREWELL).coerceIn(0f, 1f)

    private val before get() = if (turn == 0) Turn(fight.heroStart, fight.enemyMax, fight.power) else fight.turns[turn - 1]
    val now get() = fight.turns[turn]
    val dealt get() = before.enemy - now.enemy
    val taken get() = before.hero - now.hero

    /** Las barras bajan al llegar cada golpe, no antes, y suben poco a poco. */
    val hero get() = when {
        isSipping -> fight.heroStart - fight.potion + (fight.potion * sip).roundToInt()
        isRecovering -> climb(last.hero, heroAfter)
        else -> if (enemyHits && (over || phase >= HIT)) now.hero else before.hero
    }
    val enemy get() = if (enemyHits || phase >= HIT) now.enemy else before.enemy

    /** Al empezar un turno ya está recuperada, y baja al lanzar. Lo que recupera para el siguiente sube tras el golpe del enemigo. */
    val power get() = when {
        isRecovering -> climb(last.power, powerAfter)
        clock() < 0 -> fight.power
        !enemyHits -> now.left
        over || turn == fight.turns.lastIndex || phase < HIT -> now.power
        else -> climb(now.power, fight.turns[turn + 1].ready, (phase - HIT) / (1 - HIT))
    }
    private fun climb(from: Int, to: Int, part: Float = recovery) = from + ((to - from) * part).roundToInt()

    /** Cambia al empezar cada parte y cada golpe, al llegar y al acabar. */
    val beat get() = when {
        isSipping -> -4
        isArriving -> -3
        isRecovering -> -2
        over -> -1
        else -> turn * 4 + (if (enemyHits) 2 else 0) + if (phase >= HIT) 1 else 0
    }

    /** Lo que se oye en este momento. */
    fun sound(): Effect? = when {
        isSipping -> Effect.SIP
        isArriving -> null
        isRecovering -> if (heals) Effect.HEAL else null
        over -> if (fight.won) Effect.VICTORY else Effect.DEFEAT
        phase < HIT -> if (!enemyHits && now.cast != null) Effect.SPELL else null
        !enemyHits -> if (dealt > 0) Effect.HIT else if (now.windup || now.cast != null) null else Effect.MISS
        now.enemy <= 0 -> null
        taken > 0 -> Effect.HURT
        else -> if (taken < 0) Effect.HEAL else Effect.MISS
    }

    companion object {
        const val HIT = 0.5f
        const val SIP = 1f
        const val ARRIVAL = 1f
        const val FAREWELL = 1f
        const val RECOVERY = 1f
    }
}

class Battle(val playback: Playback?, val again: () -> Unit)

/** Enseña el último combate al entrar y cada vez que acaba uno nuevo. null en [Battle.playback] cuando no se está viendo nada. */
@Composable
fun rememberBattle(model: GameViewModel, s: GameState): Battle {
    val animated = LocalAnimations.current
    val isReady by model.isReady.collectAsStateWithLifecycle()
    val game by rememberUpdatedState(s)
    val clock = remember { Animatable(0f) }
    var asked by remember { mutableIntStateOf(0) }
    var playback by remember { mutableStateOf<Playback?>(null) }
    LaunchedEffect(asked, animated, isReady) {
        playback = null
        if (!animated || !isReady) return@LaunchedEffect
        suspend fun go(to: Float, millis: Int) { clock.animateTo(to, tween(millis, easing = LinearEasing)) }
        var again = asked > 0
        // Si llega otro mientras se ve uno, espera a que acabe.
        snapshotFlow { game.replay }.distinctUntilChangedBy { it?.time }.collect { fight ->
            if (fight == null || fight.turns.isEmpty() || !again && model.seenFight == fight.time) return@collect
            again = false
            val fighter = model.engine.heroFighter(game)
            val p = Playback(fight, (fight.heroMax * game.hpFraction).roundToInt(), minOf(fighter.start, fighter.full).roundToInt()) { clock.value }
            clock.snapTo(p.start)
            playback = p
            if (p.isSipping) go(-Playback.ARRIVAL, SIP_MILLIS)
            go(0f, ARRIVAL_MILLIS)
            val turns = fight.turns.size
            // Los combates largos van algo más deprisa.
            go(turns.toFloat(), (turns * (MAX_MILLIS / turns).coerceIn(300f, 1000f)).toInt())
            go(turns + Playback.FAREWELL, FAREWELL_MILLIS)
            model.seenFight = fight.time
            if (fight.won) go(turns + Playback.FAREWELL + Playback.RECOVERY, if (p.heals || p.refills) RECOVERY_MILLIS else ARRIVAL_MILLIS)
            playback = null
        }
    }
    LaunchedEffect(playback) {
        val p = playback
        if (p == null) model.isWatching.value = false else snapshotFlow { p.beat }.collect { model.isWatching.value = p.isFacing; p.sound()?.let(model.sound::play) }
    }
    DisposableEffect(Unit) { onDispose { model.isWatching.value = false } }
    return Battle(playback) { asked++ }
}

private const val SIP_MILLIS = 2_600
private const val ARRIVAL_MILLIS = 1_000
private const val FAREWELL_MILLIS = 1_600
private const val RECOVERY_MILLIS = 5_000
private const val MAX_MILLIS = 14_000f

fun resourceColor(id: String?): Color = when (id) {
    "furia" -> Palette.ochre
    "destreza" -> Palette.clay
    "fe" -> Palette.parchment
    "carcaj", "combo" -> Palette.moss
    "luna" -> Palette.violet
    else -> Palette.sky
}

/** La barra del héroe y, mientras pelea, la del enemigo enfrente. */
@Composable
fun BattleBars(engine: Engine, s: GameState, playback: Playback?) {
    val fighter = remember(s) { engine.heroFighter(s) }
    val resource = fighter.resource
    // Solo se rehace al cambiar un número, no en cada fotograma.
    val hero by remember(playback, s) { derivedStateOf { playback?.hero ?: (fighter.maxHp * engine.recovered(s)).roundToInt() } }
    val enemy by remember(playback, s) { derivedStateOf { playback?.enemy ?: 0 } }
    val power by remember(playback, s) { derivedStateOf { playback?.power ?: minOf(fighter.start, fighter.full).roundToInt() } }
    val isFacing by remember(playback) { derivedStateOf { playback?.isFacing == true } }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val max = playback?.fight?.heroMax ?: fighter.maxHp.roundToInt()
            FighterName(s.heroName)
            Gauge(tr("Vida", "Health"), hero, max, Palette.clay)
            if (resource != null && (playback != null || s.status == HeroStatus.FIGHTING)) Gauge(resource.name, power, fighter.full.roundToInt(), resourceColor(resource.id), isCounted = resource.full < Resource.FULL)
        }
        if (playback != null && isFacing) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FighterName(engine.monsterAt(playback.fight.stage).name)
            Gauge(tr("Vida", "Health"), enemy, playback.fight.enemyMax, Palette.clay)
        }
    }
}

@Composable
private fun FighterName(name: String) = Text(name, style = MaterialTheme.typography.bodyMedium, color = Palette.ochre, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun Gauge(label: String, value: Int, max: Int, color: Color, isCounted: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Muted(label)
            Text(if (max == 100) "$value" else "${number(value)} / ${number(max)}", style = MaterialTheme.typography.bodySmall)
        }
        if (isCounted) CellBar(value, max, color) else BlockBar(value.toFloat() / max(1, max), color)
    }
}

// ---------- Dibujo ----------

/** Cuánto se adelanta quien pega cuerpo a cuerpo: va, golpea a mitad y vuelve. */
fun lunge(phase: Float) = sin(phase * PI.toFloat())

/** Quien recibe el golpe parpadea un momento. */
fun blink(phase: Float, damage: Int) = if (damage > 0 && phase >= Playback.HIT && (phase * 12).toInt() % 2 == 0) 0.35f else 1f

/** Una flecha o una bola que vuela de [from] a [to] y llega a mitad del golpe. */
fun DrawScope.missile(style: Style, color: Color, from: Offset, to: Offset, phase: Float, pixel: Float) {
    val t = phase / Playback.HIT
    if (t >= 1f) return
    val x = floor((from.x + (to.x - from.x) * t) / pixel) * pixel
    val y = floor((from.y + (to.y - from.y) * t) / pixel) * pixel
    val back = if (to.x > from.x) -pixel else pixel
    if (style == Style.RANGED) {
        for (i in 0..5) drawRect(if (i == 0) Color(0xFFF8F8F8) else color, Offset(x + back * i, y), Size(pixel, pixel))
    } else {
        drawRect(color, Offset(x - pixel, y - 2 * pixel), Size(3 * pixel, 5 * pixel))
        drawRect(color, Offset(x - 2 * pixel, y - pixel), Size(5 * pixel, 3 * pixel))
        drawRect(Color(0xFFF8F8F8), Offset(x, y - pixel), Size(pixel, 2 * pixel))
        for (i in 1..3) drawRect(color, Offset(x + back * (2 * i + 2), y + if (i % 2 == 0) pixel else -pixel), Size(pixel, pixel), alpha = 1f - i * 0.25f)
    }
}

/** Lo que se ve alrededor de [center] al lanzar algo que no es un golpe. */
fun DrawScope.aura(effect: SpellEffect, center: Offset, phase: Float, pixel: Float) {
    when (effect) {
        SpellEffect.BOLT -> Unit
        SpellEffect.HEAL -> for (i in 0..4) {
            val x = center.x + (i * 5 - 10) * pixel
            val y = center.y + (6 - phase * 14 - i * 3 % 5) * pixel
            drawRect(Color(0xFF70E048), Offset(x - pixel, y), Size(3 * pixel, pixel))
            drawRect(Color(0xFF70E048), Offset(x, y - pixel), Size(pixel, 3 * pixel))
        }
        SpellEffect.SHIELD -> for (i in -9..9) {
            val curve = if (i in -5..5) 0 else if (i in -7..7) 1 else 2
            drawRect(Color(0xFFA8D8F8), Offset(center.x + (12 - curve) * pixel, center.y + i * pixel), Size(2 * pixel, pixel), alpha = 1f - phase * 0.4f)
        }
        SpellEffect.WEAKEN -> for (i in 0..3) {
            val x = center.x + (i * 5 - 8) * pixel
            val y = center.y + (phase * 10 - 8 + i % 2 * 3) * pixel
            drawRect(Color(0xFFC070F0), Offset(x - pixel, y), Size(3 * pixel, pixel))
            drawRect(Color(0xFFC070F0), Offset(x, y + pixel), Size(pixel, pixel))
        }
    }
}

/** El contorno de [sprite] encendido, por cada color uno más ancho, con chispas que suben. */
fun DrawScope.glowing(sprite: Sprite, colors: List<Color>, topLeft: Offset, beat: Float, pixel: Float) {
    colors.withIndex().reversed().forEach { (i, color) ->
        val wide = (i + 1) * pixel
        for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) silhouette(sprite, color, topLeft + Offset(dx * wide, dy * wide), pixel)
        for (n in 0..3) {
            val rise = (beat + n * 0.27f) % 1f
            val x = topLeft.x + ((n * 7 + i * 4) % (sprite.width + 2) - 1) * pixel
            val y = floor((topLeft.y + sprite.height * pixel * (0.8f - rise)) / pixel) * pixel
            drawRect(color, Offset(x, y), Size(pixel, 2 * pixel), alpha = 1f - rise)
        }
    }
}

/** Texto con borde, para que se lea sobre cualquier paisaje. No se sale por los lados. */
fun DrawScope.caption(measurer: TextMeasurer, text: String, style: TextStyle, color: Color, center: Offset, alpha: Float = 1f) {
    val laid = measurer.measure(text, style)
    val at = Offset((center.x - laid.size.width / 2).coerceIn(4.dp.toPx(), max(4.dp.toPx(), size.width - laid.size.width - 4.dp.toPx())), center.y - laid.size.height / 2)
    val edge = 2.dp.toPx()
    for ((dx, dy) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) drawText(laid, Color(0xFF0C0C18), at + Offset(dx * edge, dy * edge), alpha)
    drawText(laid, color, at, alpha)
}
