package io.github.noafs.rphealth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.calm.Breath
import io.github.noafs.rphealth.calm.Buzzer
import io.github.noafs.rphealth.calm.Meditation
import io.github.noafs.rphealth.calm.Round
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.tr
import kotlinx.coroutines.delay

/** Bajo la escena: el botón, las opciones y, al acabar, lo que se ha hecho. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeditationCard(model: GameViewModel, s: GameState) {
    val done by model.meditation.done.collectAsStateWithLifecycle()
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // Los de la última vez. Con 0, sin límite.
    var minutes by rememberSaveable { mutableIntStateOf(model.meditation.lastPlanned) }
    var isGuided by rememberSaveable { mutableStateOf(model.meditation.wasGuided) }
    var buzzes by rememberSaveable { mutableStateOf(model.meditation.buzzed) }
    done?.let { m ->
        return Card(tr("Has meditado", "You meditated")) {
            Body(if (m < 1) tr("Ha sido menos de un minuto, así que no cuenta.", "It was under a minute, so it doesn't count.") else tr("Has estado $m ${if (m == 1) "minuto" else "minutos"} junto al fuego. Cuenta igual que si lo mide otra app o lo marcas en tus tareas.", "You spent $m ${if (m == 1) "minute" else "minutes"} by the fire. It counts the same as when another app measures it or you tick it in your tasks."))
            LinkButton(tr("Entendido", "Got it"), model.meditation::dismiss)
        }
    }
    if (!isOpen) return SideButton(tr("Meditar junto al fuego", "Meditate by the fire"), Modifier.fillMaxWidth()) { isOpen = true }
    Card(tr("Meditar junto al fuego", "Meditate by the fire")) {
        val reading = if (minutes == 0) tr("Tiempo libre", "Open time") else tr("$minutes minutos", "$minutes minutes")
        Text(reading, style = MaterialTheme.typography.headlineSmall, color = Palette.ochre)
        PixelSlider(Meditation.CHOICES.indexOf(minutes) + 1, Meditation.CHOICES.size, tr("Minutos", "Minutes"), reading, min = 1) { minutes = Meditation.CHOICES[it - 1] }
        Choice(tr("Tiempo libre", "Open time"), minutes == 0) { minutes = if (minutes == 0) 10 else 0 }
        val most = model.engine.content.conversions.first { it.metric == Metric.CALM_MIN }.dailyCap.toInt()
        if (minutes > most) Muted(tr("Medita lo que quieras, pero al día cuentan $most minutos como mucho.", "Meditate as long as you like, but at most $most minutes a day count."))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val guide = tr("El fuego guía la respiración", "The fire guides your breathing")
            Body(guide, Modifier.weight(1f))
            Toggle(isGuided, onChange = { isGuided = it }, Modifier.semantics { contentDescription = guide })
        }
        val context = LocalContext.current
        if (isGuided && remember { Buzzer.of(context) != null }) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val buzz = tr("Vibrar al cambiar", "Vibrate at each change")
            Column(Modifier.weight(1f)) { Body(buzz); Muted(tr("Un toque para inspirar y dos para espirar, también con la pantalla apagada.", "One touch to breathe in and two to breathe out, even with the screen off.")) }
            Toggle(buzzes, onChange = { buzzes = it }, Modifier.semantics { contentDescription = buzz })
        }
        Muted(tr("Suena un cuenco al empezar y al acabar, con el volumen de la música del teléfono. Puedes apagar la pantalla.", "A bowl sounds at the start and at the end, at your phone's media volume. You can turn the screen off."))
        Muted(tr("Si paras antes, cuenta lo que hayas hecho.", "If you stop early, what you did still counts."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton(tr("Empezar", "Start")) { isOpen = false; model.meditate(minutes, isGuided, buzzes) }
            SideButton(tr("Ahora no", "Not now")) { isOpen = false }
        }
    }
}

/** Mientras se medita solo están el fuego, el tiempo y el botón de terminar. */
@Composable
fun CalmScreen(model: GameViewModel, s: GameState, round: Round, modifier: Modifier) {
    // La tinta electrónica no da para animar: bastan la palabra y el número.
    val animated = LocalAnimations.current && !Palette.isGray && round.isGuided
    val gone by produceState(model.meditation.gone(round), round, animated) {
        while (true) {
            // Sin animación basta con mirar el reloj cada segundo.
            val step = if (animated) FLAME_MILLIS else 1_000
            delay(step - model.meditation.gone(round) % step)
            value = model.meditation.gone(round)
        }
    }
    CalmScene(model.engine, s, gone.takeIf { animated })
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(tr("Meditando", "Meditating")) {
            if (round.isGuided) {
                val isIn = Breath.isInhaling(gone)
                val word = if (isIn) tr("Inspira", "Breathe in") else tr("Espira", "Breathe out")
                Text("$word ${(Breath.left(gone) + 999) / 1_000}", style = MaterialTheme.typography.headlineSmall, color = if (isIn) Palette.clay else resourceColor(model.engine.content.hero(s.heroId).resource))
            }
            val left = if (round.planned > 0) round.length - gone + 999 else gone
            Text(clockText(left), style = if (round.isGuided) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
            Muted(if (round.planned > 0) tr("Lo que queda.", "Time left.") else tr("Lo que llevas.", "Time so far."))
            Muted(tr("Puedes apagar la pantalla: el cuenco sonará al acabar.", "You can turn the screen off: the bowl will sound at the end."))
            SideButton(tr("Terminar", "Finish"), onClick = model.meditation::end)
        }
    }
}

private fun clockText(millis: Long) = (millis / 1_000).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
