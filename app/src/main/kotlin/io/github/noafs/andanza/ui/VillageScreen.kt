package io.github.noafs.andanza.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.andanza.BuildConfig
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.DayTasks
import io.github.noafs.andanza.core.Building
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.LevelRule
import io.github.noafs.andanza.core.Stat
import io.github.noafs.andanza.data.Save
import io.github.noafs.andanza.data.emptySampleDay
import io.github.noafs.andanza.link.LinkProblem
import io.github.noafs.andanza.link.LinkState
import io.github.noafs.andanza.link.UrdimbreLink
import kotlin.math.ceil

@Composable
fun VillageScreen(model: GameViewModel, save: Save, s: GameState, modifier: Modifier) {
    val engine = model.engine
    val content = engine.content
    VillageScene(content, s)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        engine.nextBuilding(s)?.let { next ->
            val cost = engine.buildingCost(s.village.levels[next.id] ?: 0)
            // Con tareas manda el día de Urdimbre, que puede cambiar más tarde que el reloj.
            val date = engine.lastTasks(s)?.date?.takeIf { s.tasksEnabled } ?: model.today()
            val today = s.days[date]?.villageGrowth ?: 0.0
            Card("En obras: ${next.name.lowercase()}") {
                val note = when {
                    s.village.growth < 0 -> "Se desmarcó algo que ya se había usado para construir. Faltan ${number(-s.village.growth)} para volver a cero."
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
    if (b.stat == Stat.PROVISIONS) return "una provisión cada ${if (total >= 1) "día o menos" else "${ceil(1 / total).toInt()} días"}"
    return if (b.stat == Stat.DAILY_ENERGY) "+${number(total)} al día" else "${statName(b.stat)} ${percent(total)}"
}

@Composable
private fun TasksCard(model: GameViewModel, save: Save, s: GameState) {
    val link by model.link.collectAsStateWithLifecycle()
    when (val state = link) {
        is LinkState.Off -> if (save.sampleMode) SampleCard(model, save, s) else ConnectCard(model, state.problem)
        is LinkState.Comparing -> CompareCard(model, state)
        is LinkState.Connected -> ConnectedCard(model, s, state.problem)
    }
}

@Composable
private fun ConnectCard(model: GameViewModel, problem: LinkProblem?) {
    val context = LocalContext.current
    Card("Que crezca con tus tareas") {
        problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
        Body("Ahora el poblado crece cuando te mueves. Si usas Urdimbre, puede crecer con las tareas que completas cada día.")
        Muted("Primero, en Urdimbre: Ajustes, Funciones, «Conexión con un juego» y «Conectar un juego». Después vuelve aquí. No hace falta internet.")
        MainButton("Conectar con Urdimbre", onClick = model::pair)
        val open = remember { context.packageManager.getLaunchIntentForPackage(UrdimbreLink.PACKAGE) }
        if (open != null) LinkButton("Abrir Urdimbre") { context.startActivity(open) }
        if (BuildConfig.DEBUG) LinkButton("Probar con tareas a mano") { model.setSampleMode(true) }
    }
}

@Composable
private fun CompareCard(model: GameViewModel, state: LinkState.Comparing) {
    Card("¿Es el mismo código?") {
        Body("Comprueba que Urdimbre enseña este mismo código y acéptalo en las dos apps:")
        Text(state.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displaySmall, color = Palette.ochre)
        if (state.acceptedHere) Body("Aceptado aquí. Falta aceptarlo en Urdimbre.")
        else MainButton("Es el mismo, conectar") { model.acceptCode(state.code) }
        LinkButton(if (state.acceptedHere) "Cancelar" else "No es el mismo, cancelar", model::cancelPairing)
    }
}

@Composable
private fun ConnectedCard(model: GameViewModel, s: GameState, problem: LinkProblem?) {
    var confirm by remember { mutableStateOf(false) }
    Card("Tu día en Urdimbre") {
        problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
        val day = model.engine.lastTasks(s)
        if (day == null) {
            Muted("Aún no ha llegado ningún día.")
        } else {
            day.levels.forEach { level ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Body(level.name)
                    Body(if (level.due == 0) "Nada pendiente" else "${level.done} de ${level.due}")
                }
            }
            if (day.rest) Muted("Hoy descansas: el poblado se queda como está.")
            LevelRules(model, s, day)
            TagRules(model, s, day)
        }
        Muted("Urdimbre también puede ver el nivel de tu héroe y de tu poblado. Nunca tus datos de salud.")
        LinkButton("Desconectar") { confirm = true }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("¿Desconectar Urdimbre?") },
        text = { Text("El poblado conserva lo construido y vuelve a crecer cuando te mueves. Desconéctalo también en Urdimbre.") },
        confirmButton = { TextButton(onClick = { confirm = false; model.disconnect() }) { Text("Desconectar") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } },
    )
}

private fun problemText(p: LinkProblem) = when (p) {
    LinkProblem.NOT_INSTALLED -> "Urdimbre no está instalada en este teléfono."
    LinkProblem.CLOSED -> "Urdimbre tiene la conexión apagada, o es una versión que aún no la incluye."
    LinkProblem.NOT_WAITING -> "Urdimbre no está esperando a ningún juego. Toca allí «Conectar un juego» y vuelve a probar."
    LinkProblem.BUSY -> "Otra app ha pedido conectarse antes. Cancela en Urdimbre y empieza de nuevo."
    LinkProblem.FORGOTTEN -> "Urdimbre ya no reconoce esta conexión. Hay que conectar otra vez."
    LinkProblem.ANOTHER_APP -> "La Urdimbre instalada tiene otra firma. Si es la tuya, desconecta y vuelve a conectar."
    LinkProblem.UNREADABLE -> "Android no deja leer la clave de la conexión. Si sigue pasando, desconecta y vuelve a conectar."
    LinkProblem.CANNOT_SAVE -> "No se ha podido guardar la conexión. Desconecta en Urdimbre y prueba otra vez."
    LinkProblem.LATER -> "Urdimbre no ha contestado. Se probará otra vez en un par de minutos."
}

/** Tareas marcadas a mano. Solo en la versión de pruebas. */
@Composable
private fun SampleCard(model: GameViewModel, save: Save, s: GameState) {
    val date = model.today()
    val day = save.sampleTasks.firstOrNull { it.date == date } ?: emptySampleDay(date)
    Card("Tareas de hoy (de prueba)") {
        day.levels.forEach { level ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(level.name); Muted("${level.done} de ${level.due} hechas") }
                fun set(done: Int) = model.setSampleTasks(day.copy(levels = day.levels.map { if (it.id == level.id) it.copy(done = done) else it }))
                Stepper("tareas de ${level.name}", level.done, 0..level.due, onChange = ::set)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Body("Día de descanso"); Muted("El poblado se queda como está.") }
            Toggle(day.rest, onChange = { model.setSampleTasks(day.copy(rest = it)) }, Modifier.semantics { contentDescription = "Día de descanso" })
        }
        LevelRules(model, s, day)
        day.tags.forEach { tag ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body("Hecho con «${tag.name}»", Modifier.weight(1f))
                Stepper(tag.name, tag.done, 0..tag.due) { n -> model.setSampleTasks(day.copy(tags = day.tags.map { if (it.id == tag.id) it.copy(done = n) else it })) }
            }
        }
        TagRules(model, s, day)
        LinkButton("Dejar de usar tareas") { model.setSampleMode(false) }
    }
}

@Composable
private fun LevelRules(model: GameViewModel, s: GameState, day: DayTasks) {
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
            Toggle(rule.required, onChange = { set(rule.copy(required = it)) }, Modifier.semantics { contentDescription = "${level.name} es imprescindible" })
        }
    }
}

@Composable
fun Stepper(what: String, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange(value - step) }, shape = pixelCorners, enabled = value > range.first, modifier = Modifier.semantics { contentDescription = "Quitar en $what" }) { Text("−") }
        Body("$value", Modifier.padding(horizontal = 4.dp))
        FilledTonalIconButton(onClick = { onChange(value + step) }, shape = pixelCorners, enabled = value < range.last, modifier = Modifier.semantics { contentDescription = "Añadir en $what" }) { Text("+") }
    }
}
