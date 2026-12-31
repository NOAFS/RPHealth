package io.github.noafs.rphealth.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import io.github.noafs.rphealth.Theme
import io.github.noafs.rphealth.chosenLook
import io.github.noafs.rphealth.core.Language
import io.github.noafs.rphealth.language
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import io.github.noafs.rphealth.sound.Effect
import io.github.noafs.rphealth.sound.Volume
import io.github.noafs.rphealth.sound.chosenVolume
import io.github.noafs.rphealth.tr
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.rphealth.BuildConfig
import io.github.noafs.rphealth.PrivacyActivity
import io.github.noafs.rphealth.GameViewModel
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.Event
import io.github.noafs.rphealth.core.EventKind
import io.github.noafs.rphealth.core.Exercise
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Page
import io.github.noafs.rphealth.data.OptionalAccess
import io.github.noafs.rphealth.data.HealthConnectSource
import io.github.noafs.rphealth.data.HealthStatus
import io.github.noafs.rphealth.data.Save
import io.github.noafs.rphealth.net.Diary
import io.github.noafs.rphealth.widget.WidgetKind
import io.github.noafs.rphealth.widget.canPin
import io.github.noafs.rphealth.widget.pin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun stamp() = DateTimeFormatter.ofPattern(tr("EEE d MMM, H:mm", "EEE, MMM d, H:mm"), tr("es-ES", "en-US").let(Locale::forLanguageTag))

fun dayText(day: LocalDate): String = DateTimeFormatter.ofPattern(tr("EEE d MMM", "EEE, MMM d"), tr("es-ES", "en-US").let(Locale::forLanguageTag)).format(day)

fun dateText(time: Long): String = stamp().format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

private fun eventColor(kind: EventKind): Color = when (kind) {
    EventKind.STORY, EventKind.LOOT, EventKind.TALENT, EventKind.SPELL, EventKind.RELIC, EventKind.SECRET, EventKind.ALLY, EventKind.NEIGHBOR, EventKind.LEVEL, EventKind.LEARN -> Palette.ochre
    EventKind.VICTORY, EventKind.HEALTH, EventKind.MISSION, EventKind.FAMILIAR, EventKind.CRAFT, EventKind.WORK -> Palette.moss
    EventKind.DEFEAT, EventKind.TRAP, EventKind.CURSE -> Palette.clay
    EventKind.VILLAGE, EventKind.DUNGEON, EventKind.CAMP -> Palette.sky
}

@Composable
fun EventRow(e: Event) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val time = dateText(e.time)
        Text(if (e.count > 1) tr("$time (${e.count} veces)", "$time (${e.count} times)") else time, style = MaterialTheme.typography.bodySmall, color = eventColor(e.kind))
        Body(e.text)
    }
}

private enum class LogFilter(private val es: String, private val en: String) {
    STORY("Historia", "Story"), GROWTH("Evolución", "Progress"), ROAD("Camino", "Road");

    val label get() = tr(es, en)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChronicleScreen(engine: Engine, s: GameState, modifier: Modifier) {
    var show by rememberSaveable { mutableStateOf(LogFilter.STORY) }
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { LogFilter.entries.forEach { f -> Choice(f.label, f == show) { show = f } } }
        val all = when (show) {
            // Se lee como un cuento, desde el principio.
            LogFilter.STORY -> s.chronicle.filter { it.page == Page.STORY }
            LogFilter.GROWTH -> s.chronicle.filter { it.page == Page.GROWTH }.sortedByDescending { it.time }
            LogFilter.ROAD -> (s.chronicle.filter { it.page == Page.ROAD } + s.fights.map { Event(it.time, if (it.won) EventKind.VICTORY else EventKind.DEFEAT, engine.fightText(s, it)) }).sortedByDescending { it.time }
        }
        if (all.isEmpty()) Body(tr("Todavía no hay nada que contar.", "Nothing to tell yet."))
        all.forEach { EventRow(it) }
    }
}

@Composable
fun HealthCard(status: HealthStatus, onChange: () -> Unit) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onChange() }
    fun open(intent: Intent) = try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
    Card(tr("Datos de salud", "Health data")) {
        when (status) {
            HealthStatus.READY -> Body(tr("Conectado. Se leen pasos, entrenamientos y sueño.", "Connected. Steps, workouts and sleep are read."))
            HealthStatus.PARTIAL -> Body(tr("Conectado, pero sin todos los permisos. El juego usa lo que has permitido.", "Connected, but without every permission. The game uses what you have allowed."))
            HealthStatus.NEEDS_PERMISSION -> Body(tr("Para que tu personaje gane fuerza con lo que caminas, entrenas y duermes, el juego necesita leerlo de Health Connect. Esos datos no salen del teléfono.", "To make your hero stronger with your walking, training and sleep, the game needs to read them from Health Connect. That data never leaves the phone."))
            HealthStatus.NEEDS_UPDATE -> Body(tr("Hay que instalar o actualizar Health Connect.", "Health Connect has to be installed or updated."))
            HealthStatus.UNAVAILABLE -> Body(tr("Este teléfono no tiene Health Connect. Tu personaje avanzará muy despacio, solo con la energía de cada día.", "This phone doesn't have Health Connect. Your hero will advance very slowly, with just the energy each day brings."))
        }
        when (status) {
            HealthStatus.NEEDS_PERMISSION, HealthStatus.PARTIAL -> MainButton(if (status == HealthStatus.PARTIAL) tr("Dar los que faltan", "Grant the missing ones") else tr("Conectar", "Connect")) { ask.launch(HealthConnectSource.PERMISSIONS) }
            HealthStatus.NEEDS_UPDATE -> MainButton(tr("Abrir la tienda", "Open the store")) { open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata"))) }
            HealthStatus.READY, HealthStatus.UNAVAILABLE -> Unit
        }
        if (status == HealthStatus.READY || status == HealthStatus.PARTIAL) {
            LinkButton(tr("Abrir Health Connect", "Open Health Connect")) { open(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LookCard(model: GameViewModel) {
    val look by chosenLook.collectAsStateWithLifecycle()
    Card(tr("Aspecto", "Appearance")) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // La tinta electrónica se lleva mal con lo que se mueve. Se pueden volver a poner después.
            Theme.entries.forEach { t -> Choice(t.label, t == look.theme) { model.show(look.copy(theme = t, animations = if (t == look.theme) look.animations else t != Theme.EINK && (look.animations || look.theme == Theme.EINK))) } }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val text = tr("Animaciones", "Animations")
            Body(text, Modifier.weight(1f))
            Toggle(look.animations, onChange = { model.show(look.copy(animations = it)) }, Modifier.semantics { contentDescription = text })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val text = tr("Letra fácil de leer", "Easy-to-read text")
            Body(text, Modifier.weight(1f))
            Toggle(look.easyText, onChange = { model.show(look.copy(easyText = it)) }, Modifier.semantics { contentDescription = text })
        }
    }
}

/** Ponerlos, qué enseñan y si se ponen al día con el juego cerrado. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WidgetsCard(model: GameViewModel) {
    val look by chosenLook.collectAsStateWithLifecycle()
    val background by model.background.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Card(tr("Widgets", "Widgets")) {
        Muted(tr("Para la pantalla de inicio del teléfono. Al tocarlos se abre el juego.", "For your phone's home screen. Tapping them opens the game."))
        if (remember { canPin(context) }) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WidgetKind.entries.forEach { w -> SideButton(w.label, Modifier.semantics { contentDescription = tr("Poner el widget ${w.label}", "Add the ${w.label} widget") }) { pin(context, w) } }
        }
        Muted(tr("En las barras y en los iconos, cada cosa tiene su color:", "In the bars and icons, each thing has its own color:"))
        BarColors(inksFor(look.theme, isSystemInDarkTheme()))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val text = tr("Ocultar las cifras", "Hide the figures")
            Body(text, Modifier.weight(1f))
            Toggle(look.quietWidgets, onChange = { model.show(look.copy(quietWidgets = it)) }, Modifier.semantics { contentDescription = text })
        }
        Muted(tr("La pantalla de inicio la ve cualquiera. Sin cifras, los widgets dicen lo mismo sin decir cuánto.", "Anyone can see your home screen. Without figures, the widgets say the same but not how much."))
        BackgroundPart(background, model::refreshSoon)
    }
}

@Composable
fun BackgroundPart(background: OptionalAccess, onChange: () -> Unit) {
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onChange() }
    when (background) {
        OptionalAccess.UNAVAILABLE -> Muted(tr("Se ponen al día cada vez que abres el juego.", "They are updated every time you open the game."))
        OptionalAccess.ON -> Muted(tr("Se ponen al día solos, más o menos cada hora. Para quitarlo, retira el permiso de leer en segundo plano en Health Connect.", "They update by themselves, about once an hour. To turn it off, withdraw the background reading permission in Health Connect."))
        OptionalAccess.OFF -> {
            Muted(tr("Se ponen al día cada vez que abres el juego. Si dejas que lea tus datos de salud con el juego cerrado, lo harán solos más o menos cada hora. Es opcional.", "They are updated every time you open the game. If you let it read your health data while closed, they will update by themselves about once an hour. It is optional."))
            SideButton(tr("Permitir con el juego cerrado", "Allow while closed")) { ask.launch(setOf(HealthConnectSource.BACKGROUND)) }
        }
    }
}

@Composable
private fun SoundCard(model: GameViewModel) {
    val volume by chosenVolume.collectAsStateWithLifecycle()
    Card(tr("Sonido", "Sound")) {
        VolumeRow(tr("Música", "Music"), volume.music) { model.tune(volume.copy(music = it)) }
        VolumeRow(tr("Efectos", "Effects"), volume.effects) { model.tune(volume.copy(effects = it)); model.sound.play(Effect.HIT) }
        Muted(tr("Solo suena con el juego abierto. Si ya estás oyendo algo, la música del juego no lo interrumpe.", "It only plays while the game is open. If you are already listening to something, the game's music won't interrupt it."))
    }
}

/** A cero queda tachado y sin color, para que se vea de un vistazo que está quitado. */
@Composable
private fun VolumeRow(name: String, value: Int, onChange: (Int) -> Unit) {
    val isOn = value > 0
    val reading = if (isOn) "${value * 100 / Volume.MAX}$percentSign" else tr("Apagado", "Off")
    Row(Modifier.fillMaxWidth().background(if (isOn) Palette.cardHigh else Palette.ink, pixelCorners).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = if (isOn) Palette.ochre else Palette.muted
        SpriteImage(if (isOn) speakerOn else speakerOff, Tint(color, color, Palette.clay), Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = if (isOn) Palette.parchment else Palette.muted, textDecoration = if (isOn) null else TextDecoration.LineThrough)
                Text(reading, style = MaterialTheme.typography.bodyLarge, color = color)
            }
            PixelSlider(value, Volume.MAX, name, reading, onChange)
        }
    }
}

/** Qué cuenta como ejercicio, que es lo que sube la fuerza. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseCard(model: GameViewModel, s: GameState) {
    Card(tr("Tu ejercicio", "Your exercise")) {
        Muted(tr("Lo que marques sube la fuerza. Correr sube siempre la agilidad, y los ejercicios de respiración, la inteligencia. Los pasos dan energía aunque no marques caminatas.", "Whatever you tick raises strength. Running always raises agility, and breathing exercises, intelligence. Steps give energy even if walks are not ticked."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Exercise.entries.forEach { e -> Choice(e.label(language), e in s.exercise) { model.toggleExercise(e) } }
        }
    }
}

/** La vida que tiene quien no mide el sueño. */
@Composable
private fun SleepCard(model: GameViewModel, s: GameState) {
    Card(tr("Si no hay datos de sueño", "If there is no sleep data")) {
        Muted(tr("Con qué parte de su vida pelea tu personaje el día que no llega lo que has dormido, ni hoy ni ayer.", "How much of their health your hero fights with when no sleep has been recorded, today or yesterday."))
        PercentField(s.noSleepLife, tr("Vida sin datos", "Health with no data"), 1..100) { n -> model.manage { it.copy(noSleepLife = n) } }
    }
}

@Composable
fun SettingsScreen(model: GameViewModel, save: Save, modifier: Modifier) {
    val status by model.healthStatus.collectAsStateWithLifecycle()
    val calm by model.calm.collectAsStateWithLifecycle()
    val saving by model.saving.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(tr("Idioma", "Language")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Language.entries.forEach { l -> Choice(l.label, l == language) { model.speak(l) } } }
            Muted(tr("Lo que ya está escrito en la crónica se queda como está.", "What is already written in the log stays as it is."))
        }
        save.game?.let { ExerciseCard(model, it); SleepCard(model, it); ReadingCard(model, it) }
        LookCard(model)
        WidgetsCard(model)
        SoundCard(model)
        SaveCards(model, hasGame = true)
        status?.let { HealthCard(it, model::refreshSoon) }
        CalmCard(calm, model::refreshSoon)
        SaveCalmCard(saving, model::refreshSoon)
        if (BuildConfig.DEBUG) Card(tr("Herramientas de prueba", "Test tools")) {
            Muted(tr("Solo salen en RPHealth Debug. Cambian la partida de esta app, no la de RPHealth.", "Only in RPHealth Debug. They change the game in this app, not the one in RPHealth."))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body(tr("Usar datos de salud inventados", "Use made-up health data"), Modifier.weight(1f))
                Toggle(save.madeUpHealth, onChange = model::setMadeUpHealth, Modifier.semantics { contentDescription = tr("Usar datos de salud inventados", "Use made-up health data") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideButton(tr("Adelantar 8 horas", "Skip 8 hours")) { model.skipHours(8) }
                SideButton(tr("Una semana", "One week")) { model.skipHours(24 * 7) }
            }
            if (save.clockOffset > 0) Muted(tr("El reloj del juego va ${save.clockOffset / 3_600_000} horas por delante. Se corrige al empezar de nuevo.", "The game clock is ${save.clockOffset / 3_600_000} hours ahead. Starting over sets it right."))
            DiaryPart(model.diary)
        }
        Card(tr("Partida", "Game")) {
            SideButton(tr("Empezar de nuevo", "Start over")) { confirm = true }
            Muted(tr("RPHealth ${BuildConfig.VERSION_NAME}. Software libre con licencia GPL-3.0 o posterior. Letras: Press Start 2P, VT323 y Atkinson Hyperlegible, con licencia OFL 1.1.", "RPHealth ${BuildConfig.VERSION_NAME}. Free software under the GPL-3.0 license or later. Fonts: Press Start 2P, VT323 and Atkinson Hyperlegible, under the OFL 1.1 license."))
        }
        SideButton(tr("Declaración de privacidad", "Privacy statement")) { context.startActivity(Intent(context, PrivacyActivity::class.java)) }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr("¿Empezar de nuevo?", "Start over?")) },
        text = { Text(tr("Se borran tu personaje, el poblado y la crónica de este teléfono. No se puede deshacer. Si tienes una copia en un archivo o en tu nube, esa se queda.", "The hero, the village and the log on this phone will be deleted. This can't be undone. If you have a copy in a file or in your cloud, that one stays.")) },
        confirmButton = { TextButton(onClick = { confirm = false; model.restart() }) { Text(tr("Borrar y empezar", "Delete and start")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("Cancelar", "Cancel")) } },
    )
}

@Composable
private fun DiaryPart(diary: Diary) {
    val lines by diary.lines.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Muted(tr("Registro de la conexión con tu nube: ${lines.size} líneas. Lleva horas, pasos y errores, sin direcciones, claves ni datos de salud.", "Log of the connection to your cloud: ${lines.size} lines. It holds times, steps and errors, with no addresses, keys or health data."))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SideButton(tr("Copiar registro", "Copy log"), enabled = lines.isNotEmpty()) {
            val head = "RPHealth ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL}"
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("RPHealth", (listOf(head) + lines).joinToString("\n")))
        }
        SideButton(tr("Vaciar", "Clear"), enabled = lines.isNotEmpty(), onClick = diary::clear)
    }
}

/** La meditación de otras apps, para quien quiera. No se enseña si este Health Connect no la guarda. */
@Composable
fun CalmCard(calm: OptionalAccess, onChange: () -> Unit) {
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onChange() }
    if (calm == OptionalAccess.UNAVAILABLE) return
    Card(tr("Meditación de otras apps", "Meditation from other apps")) {
        if (calm == OptionalAccess.ON) {
            Body(tr("Activada. Las sesiones de meditación que tus otras apps guardan en Health Connect suben la inteligencia.", "On. The meditation sessions your other apps save in Health Connect raise intelligence."))
            Muted(tr("Para quitarla, retira el permiso en Health Connect.", "To turn it off, withdraw the permission in Health Connect."))
        } else {
            Body(tr("Si meditas con otra app que guarda sus sesiones en Health Connect, pueden subir la inteligencia de tu personaje.", "If you meditate with another app that saves its sessions in Health Connect, they can raise your hero's intelligence."))
            Muted(tr("Es opcional. Sin ese permiso cuentan igual la respiración guiada y las etiquetas de tus tareas.", "It is optional. Without that permission, guided breathing and your task tags still count."))
            MainButton(tr("Permitir", "Allow")) { ask.launch(setOf(HealthConnectSource.CALM)) }
        }
    }
}

/** Lo meditado aquí, también en Health Connect. Va con su propio permiso, y el juego está completo sin él. */
@Composable
fun SaveCalmCard(saving: OptionalAccess, onChange: () -> Unit) {
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onChange() }
    if (saving == OptionalAccess.UNAVAILABLE) return
    Card(tr("Guardar tu meditación", "Save your meditation")) {
        if (saving == OptionalAccess.ON) {
            Body(tr("Activado. Lo que medites en el juego se guarda también en Health Connect.", "On. What you meditate in the game is also saved in Health Connect."))
            Muted(tr("Para quitarlo, retira el permiso en Health Connect.", "To turn it off, withdraw the permission in Health Connect."))
        } else {
            Body(tr("Lo que medites en el juego se puede guardar también en Health Connect, para que lo vean tus otras apps.", "What you meditate in the game can also be saved in Health Connect, for your other apps to see."))
            Muted(tr("Es opcional: en el juego cuenta igual, y nunca dos veces.", "It is optional: it counts just the same in the game, and never twice."))
            MainButton(tr("Permitir", "Allow")) { ask.launch(setOf(HealthConnectSource.SAVE)) }
        }
    }
}

/** El mismo contenido que PRIVACY.md. Si cambia uno, hay que cambiar el otro. */
@Composable
fun PrivacyText(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Body(tr("RPHealth lee estos datos de Health Connect y los usa solo para el juego:", "RPHealth reads this data from Health Connect and uses it only for the game:"))
        Body(tr("Pasos: dan energía a tu personaje, que la gasta en combatir.", "Steps: they give the hero energy, spent on fighting."))
        Body(tr("Entrenamientos (tipo y duración): correr sube la agilidad, los ejercicios de respiración la inteligencia, y el ejercicio que elijas, la fuerza.", "Workouts (type and duration): running raises agility, breathing exercises raise intelligence, and the exercise you choose raises strength."))
        Body(tr("Sueño (duración): decide la vida que tiene tu personaje ese día.", "Sleep (duration): it decides how much health the hero has that day."))
        Body(tr("Meditación (duración): la que haces en el juego y, solo si das ese permiso aparte, la de tus otras apps. Sube la inteligencia.", "Meditation (duration): what you do in the game and, only if you grant that separate permission, what your other apps save. It raises intelligence."))
        Body(tr("Si conectas Urdimbre, el juego lee de ella cuántas tareas tocaban y cuántas hiciste cada día, por nivel, y si descansabas. Nunca sus nombres. Si en Urdimbre eliges compartir alguna etiqueta, también lee su nombre y cuántas veces la cumpliste. A cambio, Urdimbre puede leer el nombre y el nivel de tu personaje y el tamaño del poblado, nunca tus datos de salud. Va cifrado y no sale del teléfono.", "If you connect Urdimbre, the game reads how many tasks were due and how many you did each day, by level, and whether you were resting. Never their names. If you choose to share a tag in Urdimbre, it also reads its name and how many times you did it. In return, Urdimbre can read your hero's name and level and the size of the village, never your health data. It is encrypted and never leaves the phone."))
        Body(tr("Si conectas Hardcover, el juego lee de tu cuenta qué libros has leído, por qué página vas y cuándo los terminaste, y guarda con la partida los títulos terminados. Pide esos datos directamente a Hardcover y no le envía nada de tu salud, de tus tareas ni de tu partida. Está apagado hasta que lo conectas.", "If you connect Hardcover, the game reads from your account which books you have read, what page you are on and when you finished them, and keeps the finished titles with your game. It asks Hardcover directly for that data and sends it nothing about your health, your tasks or your game. It is off until you connect it."))
        Body(tr("Si apuntas tus libros a mano, el juego guarda con la partida el título y el día. No salen del teléfono, salvo en tu copia.", "If you log your books by hand, the game keeps the title and the day with your game. They never leave the phone, except in your backup."))
        Body(tr("Los widgets enseñan en la pantalla de inicio lo que has hecho hoy y estos días, y ahí lo ve cualquiera que mire el teléfono. Solo están si los pones tú, y en Ajustes se pueden ocultar las cifras. Si das el permiso aparte de leer en segundo plano, el juego lee los mismos datos con la app cerrada, más o menos cada hora, para que estén al día.", "Widgets show what you have done today and these days on your home screen, where anyone looking at the phone can see it. They are only there if you add them, and you can hide the figures in Settings. If you grant the separate permission to read in the background, the game reads the same data while the app is closed, about once an hour, to keep them up to date."))
        Body(tr("Si guardas una copia de la partida en un archivo o la conectas con tu nube (Nextcloud u otro servidor WebDAV), la copia lleva la partida entera, con los totales diarios de salud de las últimas diez semanas y los títulos de tus libros. Va directa al sitio que tú pongas, cifrada con una contraseña que solo tienes tú: ni tu servidor puede leerla, ni nadie puede recuperar la contraseña si se pierde. El juego no la guarda. La de tu servidor sí, cifrada en el teléfono. Con Nextcloud, el juego no ve la tuya: tu servidor le da una propia, que se devuelve al desconectar. Está apagado hasta que lo conectas. El juego deja ahí las de los siete últimos días con copia y borra las más antiguas. Al desconectar no borra ninguna: eso está en tu mano.", "If you save a copy of your game to a file or connect it to your cloud (Nextcloud or another WebDAV server), the copy holds the whole game, with the last ten weeks' daily health totals and your book titles. It goes straight to the place you choose, encrypted with a password that only you have: not even your server can read it, and nobody can recover the password if it is lost. The game doesn't keep it. It does keep the one for your server, encrypted on the phone. With Nextcloud, the game never sees yours: your server gives it one of its own, which is handed back when you disconnect. It is off until you connect it. The game keeps the last seven days with a copy there and deletes older ones. It deletes none when you disconnect: that is up to you."))
        Body(tr("Solo usa internet para Hardcover y para tu nube, si los conectas. Fuera de esa copia, tus datos de salud no salen del teléfono. No hay cuentas propias, anuncios ni estadísticas de uso. En Health Connect solo escribe, si das ese permiso aparte, cuándo empieza y acaba cada meditación hecha en el juego.", "It only uses the internet for Hardcover and for your cloud, if you connect them. Apart from that copy, your health data never leaves the phone. There are no accounts of our own, ads or usage statistics. The only thing it writes to Health Connect, if you grant that separate permission, is when each meditation done in the game starts and ends."))
        Body(tr("Los totales diarios se guardan con la partida unas diez semanas. Después solo queda cómo iban el nivel y las stats de tu personaje, y cuántos días en total has hecho cada cosa. Puedes borrarlos con «Empezar de nuevo» o desinstalando la app, retirar los permisos en Health Connect y desconectar tu nube y Hardcover en Ajustes, y Urdimbre en Poblado.", "Daily totals are kept with your game for about ten weeks. After that, only your hero's level and stats over time remain, and how many days in all you did each thing. You can delete them with “Start over” or by uninstalling the app, withdraw the permissions in Health Connect, and disconnect your cloud and Hardcover in Settings, and Urdimbre in Village."))
    }
}
