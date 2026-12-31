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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.calm.Meditation
import io.github.noafs.rphealth.calm.Round
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.tr
import kotlinx.coroutines.delay

/** En milisegundos: se suelta el aire más despacio de lo que se toma. */
private const val INHALE = 4_000L
private const val EXHALE = 6_000L

/** Lo lleno que está el pecho a los [gone] milisegundos, de 0 a 1. */
fun breath(gone: Long): Float = (gone % (INHALE + EXHALE)).let { if (it < INHALE) it / INHALE.toFloat() else 1 - (it - INHALE) / EXHALE.toFloat() }

fun isInhaling(gone: Long) = gone % (INHALE + EXHALE) < INHALE

/** Bajo la escena: el botón, las opciones y, al acabar, lo que se ha hecho. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeditationCard(model: GameViewModel) {
    val done by model.meditation.done.collectAsStateWithLifecycle()
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableIntStateOf(10) }
    var isGuided by rememberSaveable { mutableStateOf(false) }
    done?.let { m ->
        return Card(tr("Has meditado", "You meditated")) {
            Body(if (m < 1) tr("Ha sido menos de un minuto, así que no cuenta.", "It was under a minute, so it doesn't count.") else tr("Has estado $m ${if (m == 1) "minuto" else "minutos"} junto al fuego. Cuenta igual que si lo mide otra app o lo marcas en tus tareas.", "You spent $m ${if (m == 1) "minute" else "minutes"} by the fire. It counts the same as when another app measures it or you tick it in your tasks."))
            LinkButton(tr("Entendido", "Got it"), model.meditation::dismiss)
        }
    }
    if (!isOpen) return SideButton(tr("Meditar junto al fuego", "Meditate by the fire"), Modifier.fillMaxWidth()) { isOpen = true }
    Card(tr("Meditar junto al fuego", "Meditate by the fire")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meditation.CHOICES.forEach { m -> Choice(if (m == 0) tr("Libre", "Open") else "$m min", m == minutes) { minutes = m } }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val guide = tr("El fuego guía la respiración", "The fire guides your breathing")
            Body(guide, Modifier.weight(1f))
            Toggle(isGuided, onChange = { isGuided = it }, Modifier.semantics { contentDescription = guide })
        }
        Muted(tr("Suena un cuenco al empezar y al acabar, con el volumen de la música del teléfono. Puedes apagar la pantalla.", "A bowl sounds at the start and at the end, at your phone's media volume. You can turn the screen off."))
        Muted(tr("Si paras antes, cuenta lo que hayas hecho.", "If you stop early, what you did still counts."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MainButton(tr("Empezar", "Start")) { isOpen = false; model.meditate(minutes, isGuided) }
            SideButton(tr("Ahora no", "Not now")) { isOpen = false }
        }
    }
}

/** Mientras se medita solo están el fuego, el tiempo y el botón de terminar. */
@Composable
fun CalmScreen(model: GameViewModel, s: GameState, round: Round, modifier: Modifier) {
    val animated = LocalAnimations.current
    val gone by produceState(model.meditation.gone(round), round, animated) {
        while (true) {
            // Sin animaciones basta con mirar el reloj cada segundo.
            delay(if (animated && round.isGuided) 60 else 1_000)
            value = model.meditation.gone(round)
        }
    }
    CalmScene(model.engine, s, if (round.isGuided && animated) breath(gone) else null)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(tr("Meditando", "Meditating")) {
            val left = if (round.planned > 0) round.length - gone + 999 else gone
            Text(clockText(left), style = MaterialTheme.typography.headlineSmall)
            Muted(if (round.planned > 0) tr("Lo que queda.", "Time left.") else tr("Lo que llevas.", "Time so far."))
            if (round.isGuided) Text(if (isInhaling(gone)) tr("Inspira", "Breathe in") else tr("Espira", "Breathe out"), style = MaterialTheme.typography.titleMedium, color = Palette.ochre)
            Muted(tr("Puedes apagar la pantalla: el cuenco sonará al acabar.", "You can turn the screen off: the bowl will sound at the end."))
            SideButton(tr("Terminar", "Finish"), onClick = model.meditation::end)
        }
    }
}

private fun clockText(millis: Long) = (millis / 1_000).let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }
