package io.github.noafs.rphealth.ui

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import io.github.noafs.rphealth.tr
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
import io.github.noafs.rphealth.BuildConfig
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.LevelRule
import io.github.noafs.rphealth.core.TaskLevel
import io.github.noafs.rphealth.core.Urdimbre
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.data.Save
import io.github.noafs.rphealth.data.emptySampleDay
import io.github.noafs.rphealth.link.LinkProblem
import io.github.noafs.rphealth.link.LinkState
import io.github.noafs.rphealth.link.UrdimbreLink

@Composable
fun VillageScreen(model: GameViewModel, save: Save, s: GameState, modifier: Modifier, open: (String) -> Unit) {
    val engine = model.engine
    VillageScene(engine, s, model.today(), open = open)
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
                    s.tasksEnabled -> tasksNote(engine, s, s.days[date]?.tasks)
                    else -> tr("Hoy aún no crece: cuenta cuando te mueves.", "No growth yet today: it counts when you move.")
                }
                Bar(tr("Crecimiento", "Growth"), "${number(s.village.growth.coerceAtLeast(0.0))} / ${number(cost)}", s.village.growth / cost, Palette.moss, note)
            }
        }
        BuildingsCard(model, s, open)
        StoreCard(model, s)
        TasksCard(model, save, s)
    }
}

private val TaskLevel.label get() = Urdimbre.nameOf(this, language)

/** Qué falta para que las tareas de hoy hagan crecer el poblado. */
private fun tasksNote(engine: Engine, s: GameState, day: DayTasks?): String {
    val needed = day?.let { engine.stillNeeded(s, it) }.orEmpty()
    return when {
        day == null -> tr("Aún no ha llegado el día de hoy de tus tareas.", "Today's tasks haven't arrived yet.")
        needed.isNotEmpty() -> needed.entries.joinToString(tr(" y ", " and ")) { (level, n) -> "$n ${tr("de", "of")} «${level.label}»" }
            .let { tr("Hoy aún no crece. Te falta terminar $it, y entonces contará todo lo que lleves hecho.", "No growth yet today. You still need to finish $it, and then everything you have done will count.") }
        day.rest -> tr("Hoy descansas: nada es imprescindible, y todo lo que hagas suma.", "You are resting today: nothing is a must, and everything you do counts.")
        else -> tr("Hoy aún no crece: cuenta en cuanto termines una tarea.", "No growth yet today: it counts as soon as you finish a task.")
    }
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
        if (BuildConfig.DEBUG) Muted(tr("Urdimbre se conecta con un solo juego. Si conectas RPHealth Debug, RPHealth deja de recibir tus tareas hasta que lo conectes otra vez.", "Urdimbre connects to only one game. If you connect RPHealth Debug, RPHealth stops getting your tasks until you connect it again."))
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
                    Body(level.label)
                    Body(if (level.due == 0) tr("Nada pendiente", "Nothing pending") else tr("${level.done} de ${level.due}", "${level.done} of ${level.due}"))
                }
            }
            if (day.rest) Muted(tr("Hoy descansas: nada es imprescindible, y todo lo que hagas suma.", "You are resting today: nothing is a must, and everything you do counts."))
            LevelRules(model, s, day)
            TagRules(model, s, day)
        }
        Muted(tr("Urdimbre también puede ver el nivel de tu personaje y de tu poblado. Nunca tus datos de salud.", "Urdimbre can also see your hero's name and level and the size of your village. Never your health data."))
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

/** Tareas marcadas a mano. Solo en RPHealth Debug. */
@Composable
private fun SampleCard(model: GameViewModel, save: Save, s: GameState) {
    val date = model.today()
    val day = save.sampleTasks.firstOrNull { it.date == date } ?: emptySampleDay(date)
    Card(tr("Tareas de hoy (de prueba)", "Today's tasks (test)")) {
        day.levels.forEach { level ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Body(level.label); Muted(tr("${level.done} de ${level.due} hechas", "${level.done} of ${level.due} done")) }
                fun set(done: Int) = model.setSampleTasks(day.copy(levels = day.levels.map { if (it.id == level.id) it.copy(done = done) else it }))
                Stepper(tr("tareas de ${level.label}", "${level.label} tasks"), level.done, 0..level.due, onChange = ::set)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Body(tr("Día de descanso", "Rest day")); Muted(tr("Nada es imprescindible, y todo lo que se haga suma.", "Nothing is a must, and everything done counts.")) }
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
            Column(Modifier.weight(1f)) { Body(level.label); Muted(tr("Hasta ${rule.growth} al día", "Up to ${rule.growth} a day")) }
            Stepper(tr("aporte de ${level.label}", "${level.label} value"), rule.growth, 0..12) { set(rule.copy(growth = it)) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(if (rule.margin > 0) tr("Imprescindible: si faltan más de las que perdona el margen, ese día no crece. Descansando no se exige", "Must-do: if more are missing than the margin allows, the village doesn't grow that day. Not asked for on rest days") else tr("Imprescindible: si queda alguna sin hacer, ese día no crece. Descansando no se exige", "Must-do: if any is left undone, the village doesn't grow that day. Not asked for on rest days"), Modifier.weight(1f).padding(end = 12.dp))
            Toggle(rule.required, onChange = { set(rule.copy(required = it)) }, Modifier.semantics { contentDescription = tr("${level.label} es imprescindible", "${level.label} is a must-do") })
        }
        if (rule.required) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Muted(tr("Margen de error: el día vale aunque falte alguna", "Margin of error: the day counts even if a few are missing"), Modifier.weight(1f).padding(end = 12.dp))
            Toggle(rule.margin > 0, onChange = { set(rule.copy(margin = if (it) FIRST_MARGIN else 0)) }, Modifier.semantics { contentDescription = tr("Margen de error en ${level.label}", "Margin of error for ${level.label}") })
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
