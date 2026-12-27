package io.github.noafs.andanza.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Building
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.LevelRule
import io.github.noafs.andanza.core.Stat
import io.github.noafs.andanza.data.SampleTasks
import io.github.noafs.andanza.data.Save

@Composable
fun VillageScreen(model: GameViewModel, save: Save, s: GameState, modifier: Modifier) {
    val engine = model.engine
    val content = engine.content
    VillageScene(content, s)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        engine.nextBuilding(s)?.let { next ->
            val cost = engine.buildingCost(s.village.levels[next.id] ?: 0)
            val today = s.days[model.today()]?.villageGrowth ?: 0.0
            Card("En obras: ${next.name.lowercase()}") {
                val note = when {
                    today > 0 -> "Hoy ha crecido ${number(today)}."
                    s.tasksEnabled -> "Hoy aún no crece: cuenta cuando terminas lo imprescindible."
                    else -> "Hoy aún no crece: cuenta cuando te mueves."
                }
                Bar("Crecimiento", "${number(s.village.growth.coerceAtLeast(0.0))} / ${number(cost)}", s.village.growth / cost, Palette.moss, note)
            }
        }
        Card("Edificios") {
            Muted("Se construyen solos, empezando por el más atrasado. Si quieres, elige tú el siguiente.")
            val next = engine.nextBuilding(s)?.id
            content.buildings.forEach { b ->
                val level = s.village.levels[b.id] ?: 0
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Body(if (level == 0) "${b.name}, sin construir" else "${b.name}, nivel $level")
                        Muted(b.text + if (level > 0) " Ahora: ${effect(b, level)}." else "")
                    }
                    when {
                        level >= content.rules.buildingMaxLevel -> Muted("Completo")
                        b.id == next -> Text("Siguiente", color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
                        else -> TextButton(onClick = { val now = model.now(); model.manage { chooseBuilding(it, b.id, now) } }) { Text("Elegir") }
                    }
                }
            }
        }
        TasksCard(model, save, s)
    }
}

private fun effect(b: Building, level: Int): String {
    val total = b.perLevel * level
    return if (b.stat == Stat.DAILY_ENERGY) "+${number(total)} al día" else "${statName(b.stat)} ${percent(total)}"
}

/** Con tareas de prueba hasta que exista la conexión con Urdimbre. */
@Composable
private fun TasksCard(model: GameViewModel, save: Save, s: GameState) {
    if (!s.tasksEnabled) {
        Card("Que crezca con tus tareas") {
            Body("Ahora el poblado crece cuando te mueves. También puede crecer con las tareas que completas cada día.")
            Muted("La conexión con Urdimbre llegará más adelante. Mientras, puedes probarlo marcando tareas a mano.")
            Button(onClick = { model.manage { connectTasks(it, SampleTasks.defaultRules) } }) { Text("Probar con tareas a mano") }
        }
        return
    }
    val date = model.today()
    val day = save.sampleTasks.firstOrNull { it.date == date } ?: SampleTasks.emptyDay(date)
    Card("Tareas de hoy (de prueba)") {
        day.levels.forEach { level ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(level.name); Muted("${level.done} de ${level.due} hechas") }
                fun set(done: Int) = model.setSampleTasks(day.copy(levels = day.levels.map { if (it.id == level.id) it.copy(done = done) else it }))
                Stepper("tareas de ${level.name}", level.done, 0..level.due, ::set)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Body("Día de descanso"); Muted("El poblado se queda como está.") }
            Switch(day.rest, onCheckedChange = { model.setSampleTasks(day.copy(rest = it)) }, Modifier.semantics { contentDescription = "Día de descanso" })
        }
        Text("Cuánto aporta cada nivel", style = MaterialTheme.typography.titleMedium)
        day.levels.forEach { level ->
            val rule = s.levelRules[level.id] ?: LevelRule(1, false)
            fun set(r: LevelRule) { val now = model.now(); model.manage { changeLevelRule(it, level.id, r, now) } }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(level.name); Muted("Hasta ${rule.growth} al día") }
                Stepper("aporte de ${level.name}", rule.growth, 0..12) { set(rule.copy(growth = it)) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Muted("Imprescindible: si queda alguna sin hacer, ese día no crece", Modifier.weight(1f).padding(end = 12.dp))
                Switch(rule.required, onCheckedChange = { set(rule.copy(required = it)) }, Modifier.semantics { contentDescription = "${level.name} es imprescindible" })
            }
        }
        LinkButton("Dejar de usar tareas") { model.manage { disconnectTasks(it) } }
    }
}

@Composable
private fun Stepper(what: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange(value - 1) }, enabled = value > range.first, modifier = Modifier.semantics { contentDescription = "Quitar en $what" }) { Text("−") }
        Body("$value", Modifier.padding(horizontal = 4.dp))
        FilledTonalIconButton(onClick = { onChange(value + 1) }, enabled = value < range.last, modifier = Modifier.semantics { contentDescription = "Añadir en $what" }) { Text("+") }
    }
}
