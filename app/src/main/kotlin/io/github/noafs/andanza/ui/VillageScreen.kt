package io.github.noafs.andanza.ui

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import io.github.noafs.andanza.tr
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
    val seen = s.village.levelsSeen(model.today())
    VillageScene(engine, s, model.today())
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        engine.nextBuilding(s)?.let { next ->
            val cost = engine.buildingCost(s.village.levels[next.id] ?: 0)
            // Con tareas manda el día de Urdimbre, que puede cambiar más tarde que el reloj.
            val date = engine.lastTasks(s)?.date?.takeIf { s.tasksEnabled } ?: model.today()
            val today = s.days[date]?.villageGrowth ?: 0.0
            Card(tr("En obras: ${next.name.lowercase()}", "Building: ${next.name.lowercase()}")) {
                val note = when {
                    s.village.growth < 0 -> tr("Se desmarcó algo que ya se había usado para construir. Faltan ${number(-s.village.growth)} para volver a cero.", "Something already used for building was unticked. ${number(-s.village.growth)} to go to get back to zero.")
                    today > 0 -> tr("Hoy ha crecido ${number(today)}.", "Grew ${number(today)} today.")
                    s.tasksEnabled -> tr("Hoy aún no crece: cuenta cuando terminas lo imprescindible.", "No growth yet today: it counts once the must-dos are done.")
                    else -> tr("Hoy aún no crece: cuenta cuando te mueves.", "No growth yet today: it counts when you move.")
                }
                Bar(tr("Crecimiento", "Growth"), "${number(s.village.growth.coerceAtLeast(0.0))} / ${number(cost)}", s.village.growth / cost, Palette.moss, note)
            }
        }
        Card(tr("Edificios", "Buildings")) {
            Muted(tr("Se construyen solos, empezando por el más atrasado. Si quieres, elige tú el siguiente.", "They get built automatically, starting with the one furthest behind. If you like, choose the next one."))
            val next = engine.nextBuilding(s)?.id
            content.buildings.filter { engine.trades.canBuild(s, it) }.forEach { b ->
                val level = s.village.levels[b.id] ?: 0
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Body(if (level == 0) tr("${b.name}, sin construir", "${b.name}, not built") else tr("${b.name}, nivel $level", "${b.name}, level $level"))
                        Muted(b.text + if (level > 0 && b.stat != null) tr(" Ahora: ${effect(b, level)}.", " Now: ${effect(b, level)}.") else "")
                        if (level > (seen[b.id] ?: 0)) Muted(tr("Terminado hoy. Mañana se quitan los andamios.", "Finished today. The scaffolding comes down tomorrow."))
                    }
                    when {
                        level >= content.rules.buildingMaxLevel -> Muted(tr("Completo", "Complete"))
                        b.id == next -> Text(tr("Siguiente", "Next"), color = Palette.ochre, style = MaterialTheme.typography.bodyMedium)
                        else -> TextButton(onClick = { val now = model.now(); model.manage { chooseBuilding(it, b.id, now) } }) { Text(tr("Elegir", "Choose")) }
                    }
                }
            }
            val waiting = content.buildings.count { !engine.trades.canBuild(s, it) }
            if (waiting > 0) Muted(if (waiting == 1) tr("Queda uno por descubrir más adelante en el camino.", "One left to discover further along the road.") else tr("Quedan $waiting por descubrir más adelante en el camino.", "$waiting left to discover further along the road."))
        }
        TradesCard(model, s)
        StoreCard(model, s)
        TasksCard(model, save, s)
    }
}

private fun effect(b: Building, level: Int): String {
    val total = b.perLevel * level
    val stat = b.stat ?: return ""
    if (b.stat == Stat.PROVISIONS) return tr("una provisión cada ${if (total >= 1) "día o menos" else "${ceil(1 / total).toInt()} días"}", "one provision every ${if (total >= 1) "day or less" else "${ceil(1 / total).toInt()} days"}")
    return if (b.stat == Stat.DAILY_ENERGY) tr("+${number(total)} al día", "+${number(total)} a day") else "${statName(stat)} ${percent(total)}"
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
    Card(tr("Que crezca con tus tareas", "Grow it with your tasks")) {
        problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
        Body(tr("Ahora el poblado crece cuando te mueves. Si usas Urdimbre, puede crecer con las tareas que completas cada día.", "The village now grows when you move. If you use Urdimbre, it can grow with the tasks you complete each day."))
        Muted(tr("Primero, en Urdimbre: Ajustes, Funciones, «Conexión con un juego» y «Conectar un juego». Después vuelve aquí. No hace falta internet.", "First, in Urdimbre: Settings, Features, “Connection with a game” and “Connect a game”. Then come back here. No internet needed."))
        MainButton(tr("Conectar con Urdimbre", "Connect to Urdimbre"), onClick = model::pair)
        val open = remember { context.packageManager.getLaunchIntentForPackage(UrdimbreLink.PACKAGE) }
        if (open != null) LinkButton(tr("Abrir Urdimbre", "Open Urdimbre")) { context.startActivity(open) }
        if (BuildConfig.DEBUG) LinkButton(tr("Probar con tareas a mano", "Try with manual tasks")) { model.setSampleMode(true) }
    }
}

@Composable
private fun CompareCard(model: GameViewModel, state: LinkState.Comparing) {
    Card(tr("¿Es el mismo código?", "Is it the same code?")) {
        Body(tr("Comprueba que Urdimbre enseña este mismo código y acéptalo en las dos apps:", "Check that Urdimbre shows this same code and accept it in both apps:"))
        Text(state.code.chunked(3).joinToString(" "), style = MaterialTheme.typography.displaySmall, color = Palette.ochre)
        if (state.acceptedHere) Body(tr("Aceptado aquí. Falta aceptarlo en Urdimbre.", "Accepted here. Now accept it in Urdimbre."))
        else MainButton(tr("Es el mismo, conectar", "It's the same, connect")) { model.acceptCode(state.code) }
        LinkButton(if (state.acceptedHere) tr("Cancelar", "Cancel") else tr("No es el mismo, cancelar", "It's different, cancel"), model::cancelPairing)
    }
}

@Composable
private fun ConnectedCard(model: GameViewModel, s: GameState, problem: LinkProblem?) {
    var confirm by remember { mutableStateOf(false) }
    Card(tr("Tu día en Urdimbre", "Your day in Urdimbre")) {
        problem?.let { Text(problemText(it), style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
        val day = model.engine.lastTasks(s)
        if (day == null) {
            Muted(tr("Aún no ha llegado ningún día.", "No days have arrived yet."))
        } else {
            day.levels.forEach { level ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Body(level.name)
                    Body(if (level.due == 0) tr("Nada pendiente", "Nothing pending") else tr("${level.done} de ${level.due}", "${level.done} of ${level.due}"))
                }
            }
            if (day.rest) Muted(tr("Hoy descansas: el poblado se queda como está.", "You are resting today: the village stays as it is."))
            LevelRules(model, s, day)
            TagRules(model, s, day)
        }
        Muted(tr("Urdimbre también puede ver el nivel de tu héroe y de tu poblado. Nunca tus datos de salud.", "Urdimbre can also see your hero's name and level and the size of your village. Never your health data."))
        LinkButton(tr("Desconectar", "Disconnect")) { confirm = true }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr("¿Desconectar Urdimbre?", "Disconnect Urdimbre?")) },
        text = { Text(tr("El poblado conserva lo construido y vuelve a crecer cuando te mueves. Desconéctalo también en Urdimbre.", "The village keeps what is built and grows again when you move. Disconnect it in Urdimbre too.")) },
        confirmButton = { TextButton(onClick = { confirm = false; model.disconnect() }) { Text(tr("Desconectar", "Disconnect")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Cancelar", "Cancel")) } },
    )
}

private fun problemText(p: LinkProblem) = when (p) {
    LinkProblem.NOT_INSTALLED -> tr("Urdimbre no está instalada en este teléfono.", "Urdimbre is not installed on this phone.")
    LinkProblem.CLOSED -> tr("Urdimbre tiene la conexión apagada, o es una versión que aún no la incluye.", "Urdimbre has the connection turned off, or is a version that doesn't have it yet.")
    LinkProblem.NOT_WAITING -> tr("Urdimbre no está esperando a ningún juego. Toca allí «Conectar un juego» y vuelve a probar.", "Urdimbre is not waiting for a game. Tap “Connect a game” there and try again.")
    LinkProblem.BUSY -> tr("Otra app ha pedido conectarse antes. Cancela en Urdimbre y empieza de nuevo.", "Another app asked to connect first. Cancel in Urdimbre and start again.")
    LinkProblem.FORGOTTEN -> tr("Urdimbre ya no reconoce esta conexión. Hay que conectar otra vez.", "Urdimbre no longer recognizes this connection. You need to connect again.")
    LinkProblem.ANOTHER_APP -> tr("La Urdimbre instalada tiene otra firma. Si es la tuya, desconecta y vuelve a conectar.", "The installed Urdimbre has a different signature. If it is yours, disconnect and connect again.")
    LinkProblem.UNREADABLE -> tr("Android no deja leer la clave de la conexión. Si sigue pasando, desconecta y vuelve a conectar.", "Android won't let the connection key be read. If it keeps happening, disconnect and connect again.")
    LinkProblem.CANNOT_SAVE -> tr("No se ha podido guardar la conexión. Desconecta en Urdimbre y prueba otra vez.", "The connection couldn't be saved. Disconnect in Urdimbre and try again.")
    LinkProblem.LATER -> tr("Urdimbre no ha contestado. Se probará otra vez en un par de minutos.", "Urdimbre didn't answer. The game will try again in a couple of minutes.")
}

/** Tareas marcadas a mano. Solo en la versión de pruebas. */
@Composable
private fun SampleCard(model: GameViewModel, save: Save, s: GameState) {
    val date = model.today()
    val day = save.sampleTasks.firstOrNull { it.date == date } ?: emptySampleDay(date)
    Card(tr("Tareas de hoy (de prueba)", "Today's tasks (test)")) {
        day.levels.forEach { level ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(level.name); Muted(tr("${level.done} de ${level.due} hechas", "${level.done} of ${level.due} done")) }
                fun set(done: Int) = model.setSampleTasks(day.copy(levels = day.levels.map { if (it.id == level.id) it.copy(done = done) else it }))
                Stepper(tr("tareas de ${level.name}", "${level.name} tasks"), level.done, 0..level.due, onChange = ::set)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Body(tr("Día de descanso", "Rest day")); Muted(tr("El poblado se queda como está.", "The village stays as it is.")) }
            Toggle(day.rest, onChange = { model.setSampleTasks(day.copy(rest = it)) }, Modifier.semantics { contentDescription = tr("Día de descanso", "Rest day") })
        }
        LevelRules(model, s, day)
        day.tags.forEach { tag ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body(tr("Hecho con «${tag.name}»", "Done with “${tag.name}”"), Modifier.weight(1f))
                Stepper(tag.name, tag.done, 0..tag.due) { n -> model.setSampleTasks(day.copy(tags = day.tags.map { if (it.id == tag.id) it.copy(done = n) else it })) }
            }
        }
        TagRules(model, s, day)
        LinkButton(tr("Dejar de usar tareas", "Stop using tasks")) { model.setSampleMode(false) }
    }
}

/** Con el que se enciende el margen. */
private const val FIRST_MARGIN = 10

@Composable
private fun LevelRules(model: GameViewModel, s: GameState, day: DayTasks) {
    Text(tr("Cuánto aporta cada nivel", "What each level is worth"), style = MaterialTheme.typography.titleMedium)
    day.levels.forEach { level ->
        val rule = s.levelRules[level.id] ?: LevelRule(1, false)
        fun set(r: LevelRule) { val now = model.now(); model.manage { changeLevelRule(it, level.id, r, now) } }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Body(level.name); Muted(tr("Hasta ${rule.growth} al día", "Up to ${rule.growth} a day")) }
            Stepper(tr("aporte de ${level.name}", "${level.name} value"), rule.growth, 0..12) { set(rule.copy(growth = it)) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(tr("Imprescindible: si queda alguna sin hacer, ese día no crece", "Must-do: if any is left undone, the village doesn't grow that day"), Modifier.weight(1f).padding(end = 12.dp))
            Toggle(rule.required, onChange = { set(rule.copy(required = it)) }, Modifier.semantics { contentDescription = tr("${level.name} es imprescindible", "${level.name} is a must-do") })
        }
        if (rule.required) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(tr("Margen de error: el día vale aunque falte alguna", "Margin of error: the day counts even if a few are missing"), Modifier.weight(1f).padding(end = 12.dp))
            Toggle(rule.margin > 0, onChange = { set(rule.copy(margin = if (it) FIRST_MARGIN else 0)) }, Modifier.semantics { contentDescription = tr("Margen de error en ${level.name}", "Margin of error for ${level.name}") })
        }
        if (rule.required && rule.margin > 0) {
            PercentField(rule.margin, tr("Cuánto puede faltar", "How much can be missing"), 1..LevelRule.MAX_MARGIN) { set(rule.copy(margin = it)) }
            val due = level.due.takeIf { it > 1 } ?: 6
            Muted(tr("De $due, basta con ${rule.needed(due)}. Se redondea a tu favor, pero siempre hay que hacer al menos la mitad, y si solo hay una, esa. Lo que falte no suma.", "Out of $due, ${rule.needed(due)} will do. It rounds in your favor, but at least half must always be done, and if there is only one, that one. What is missing adds nothing."))
        }
    }
}

/** Un tanto por ciento escrito a mano. Fuera de [range] no se guarda. */
@Composable
fun PercentField(value: Int, label: String, range: IntRange, onChange: (Int) -> Unit) {
    var typed by remember(value) { mutableStateOf("$value") }
    val number = typed.toIntOrNull()
    OutlinedTextField(
        typed, { new -> typed = new.filter { it.isDigit() }.take(3); typed.toIntOrNull()?.takeIf { it in range && it != value }?.let(onChange) },
        Modifier.fillMaxWidth(), label = { Text(label) }, suffix = { Text("%") }, singleLine = true, shape = pixelCorners, isError = number !in range,
        supportingText = if (number in range) null else ({ Text(tr("Entre ${range.first} y ${range.last}.", "Between ${range.first} and ${range.last}.")) }),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
fun Stepper(what: String, value: Int, range: IntRange, step: Int = 1, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onChange(value - step) }, shape = pixelCorners, enabled = value > range.first, modifier = Modifier.semantics { contentDescription = tr("Quitar en $what", "Decrease $what") }) { Text("−") }
        Body("$value", Modifier.padding(horizontal = 4.dp))
        FilledTonalIconButton(onClick = { onChange(value + step) }, shape = pixelCorners, enabled = value < range.last, modifier = Modifier.semantics { contentDescription = tr("Añadir en $what", "Increase $what") }) { Text("+") }
    }
}
