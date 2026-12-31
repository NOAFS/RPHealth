package io.github.noafs.rphealth.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Region
import io.github.noafs.rphealth.core.Talents
import io.github.noafs.rphealth.tr

/** Corregir lo que el héroe eligió solo en una zona. Nada cambia hasta confirmarlo. */
@Composable
fun ResetCard(model: GameViewModel, s: GameState, r: Region) {
    if (s.regions[r.id]?.learned.isNullOrEmpty()) return
    val max = model.engine.content.rules.maxResets
    var isOpen by remember { mutableStateOf(false) }
    Card(tr("Reiniciar esta zona", "Reset this region")) {
        if (isOpen && model.engine.canReset(s, r.id)) ResetForm(model, s, r) { isOpen = false }
        else {
            Muted(tr("Para corregir lo que se eligió solo: olvida estos talentos y elige otros, o pasa parte de lo ganado aquí a una zona con una stat en común.", "To correct what was chosen on its own: forget these talents and pick others, or move part of what was earned here to a region that shares a stat."))
            if (r.id in s.renewed) Body(tr("Los talentos han cambiado: puedes repartir esta zona de nuevo una vez, ahora mismo y sin gastar reinicios.", "The talents have changed: you can share out this region again once, right now and without spending resets."))
            else Body(if (s.resets == 1) tr("Te queda 1 reinicio.", "You have 1 reset left.") else tr("Te quedan ${s.resets} reinicios.", "You have ${s.resets} resets left."))
            Muted(tr("Cada nivel de ${s.heroName} te da uno, y se guardan $max como mucho.", "Each of ${s.heroName}'s levels gives you one, and you can keep $max at most."))
            if (model.engine.canReset(s, r.id)) SideButton(tr("Elegir de nuevo", "Choose again")) { isOpen = true }
            else if (s.resets > 0) Muted(tr("Se puede mientras acampa o se repone de una derrota.", "Available while they camp or recover from a defeat."))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResetForm(model: GameViewModel, s: GameState, r: Region, close: () -> Unit) {
    val engine = model.engine
    val talents = engine.talents
    var moves by remember { mutableStateOf(emptyMap<String, Int>()) }
    var picks by remember { mutableStateOf(emptyList<String>()) }
    var shown by remember { mutableStateOf<String?>(null) }
    val result = talents.reset(s, r.id, moves, picks)

    val near = engine.content.regions.filter { it != r && talents.worth(r, it) > 0 }
    Heading(tr("Pasar lo ganado a otra zona", "Move what was earned to another region"))
    near.forEach { to ->
        val n = moves[to.id] ?: 0
        val level = talents.level(s, to.id)
        if (level == 0) {
            Column { Body(to.name); Muted(tr("Antes tiene que ganar allí su primer talento.", "The first talent there has to be won first.")) }
            return@forEach
        }
        val canMore = talents.reset(s, r.id, moves + (to.id to n + 1), emptyList()) != null
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Body(to.name)
                Muted((if (n == 0) tr("Nivel $level", "Level $level") else tr("Nivel $level, pasa al ${level + n}", "Level $level, up to ${level + n}")) + if (talents.worth(r, to) < 1) tr(". Aquí vale la mitad", ". Worth half here") else "")
            }
            Stepper(tr("niveles de ${to.name}", "${to.name} levels"), n, 0..if (canMore) n + 1 else n) { v ->
                moves = moves + (to.id to v)
                picks = possible(talents, s, r, moves, picks)
            }
        }
    }
    Muted(tr("Lo que no pases se queda aquí. Si esta zona baja de nivel, también baja hasta qué arma suya sabe usar.", "Whatever you don't move stays here. If this region drops in level, so does the best weapon of it they can use."))

    for (zone in listOf(r) + near.filter { (moves[it.id] ?: 0) > 0 }) {
        val before = if (zone == r) emptyList() else s.regions[zone.id]?.learned.orEmpty()
        val count = (result?.regions?.get(zone.id)?.learned?.size ?: 0) - before.size
        val mine = picks.filter { talents.regionOf(it) == zone }
        Heading(tr("${zone.name}: ${mine.size} de $count elegidos", "${zone.name}: ${mine.size} of $count chosen"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            zone.talents.filter { it.id in mine || it.id !in before && talents.reset(s, r.id, moves, picks + it.id) != null }.forEach { t ->
                Choice(t.name, t.id in mine) {
                    shown = t.id
                    picks = if (t.id in mine) possible(talents, s, r, moves, picks - t.id) else picks + t.id
                }
            }
        }
        shown?.let(talents::talent)?.takeIf { it in zone.talents }?.let { Muted("${it.name}: ${talentText(it)}") }
        val rest = result?.regions?.get(zone.id)?.learned.orEmpty().filter { it !in before && it !in mine }.mapNotNull { talents.talent(it)?.name }
        if (rest.isNotEmpty()) Muted(tr("Si no eliges más, completa él: ${rest.joinToString(", ")}.", "If you pick no more, the hero adds: ${rest.joinToString(", ")}."))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MainButton(tr("Reiniciar", "Reset"), enabled = result != null && result.regions.mapValues { it.value.learned.toSet() } != s.regions.mapValues { it.value.learned.toSet() }) {
            val now = model.now()
            val (m, p) = moves to picks
            model.manage { resetTalents(it, r.id, m, p, now) }
            close()
        }
        TextButton(onClick = tapped(close)) { Text(tr("Cancelar", "Cancel")) }
    }
}

/** Los elegidos que siguen cabiendo, en el mismo orden. */
private fun possible(talents: Talents, s: GameState, r: Region, moves: Map<String, Int>, picks: List<String>): List<String> =
    picks.fold(emptyList()) { kept, id -> if (talents.reset(s, r.id, moves, kept + id) != null) kept + id else kept }

@Composable
private fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)
