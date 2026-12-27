package io.github.noafs.andanza.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import io.github.noafs.andanza.BuildConfig
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.Event
import io.github.noafs.andanza.core.EventKind
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.data.HealthConnectSource
import io.github.noafs.andanza.data.HealthStatus
import io.github.noafs.andanza.data.Save
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("EEE d MMM, H:mm", Locale.forLanguageTag("es-ES"))

private fun eventColor(kind: EventKind): Color = when (kind) {
    EventKind.STORY, EventKind.LOOT, EventKind.TALENT, EventKind.SPELL, EventKind.RELIC, EventKind.SECRET, EventKind.ALLY -> Palette.ochre
    EventKind.VICTORY, EventKind.HEALTH, EventKind.MISSION, EventKind.FAMILIAR, EventKind.CRAFT -> Palette.moss
    EventKind.DEFEAT, EventKind.TRAP -> Palette.clay
    EventKind.VILLAGE, EventKind.DUNGEON, EventKind.CAMP -> Palette.sky
}

@Composable
fun EventRow(e: Event) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val time = stamp.format(Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()))
        Text(if (e.count > 1) "$time (${e.count} veces)" else time, style = MaterialTheme.typography.bodySmall, color = eventColor(e.kind))
        Body(e.text)
    }
}

@Composable
fun ChronicleScreen(s: GameState, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        s.chronicle.sortedByDescending { it.time }.forEach { EventRow(it) }
    }
}

@Composable
fun HealthCard(status: HealthStatus, onChange: () -> Unit) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onChange() }
    fun open(intent: Intent) = try { context.startActivity(intent) } catch (_: ActivityNotFoundException) { }
    Card("Datos de salud") {
        when (status) {
            HealthStatus.READY -> Body("Conectado. Se leen pasos, pisos, entrenamientos y sueño.")
            HealthStatus.PARTIAL -> Body("Conectado, pero sin todos los permisos. El juego usa lo que has permitido.")
            HealthStatus.NEEDS_PERMISSION -> Body("Para que el héroe se haga fuerte con lo que caminas, entrenas y duermes, necesita leerlo de Health Connect. Esos datos no salen del teléfono.")
            HealthStatus.NEEDS_UPDATE -> Body("Hay que instalar o actualizar Health Connect.")
            HealthStatus.UNAVAILABLE -> Body("Este teléfono no tiene Health Connect. El héroe avanzará muy despacio, solo con la energía de cada día.")
        }
        when (status) {
            HealthStatus.NEEDS_PERMISSION, HealthStatus.PARTIAL -> MainButton(if (status == HealthStatus.PARTIAL) "Dar los que faltan" else "Conectar") { ask.launch(HealthConnectSource.PERMISSIONS) }
            HealthStatus.NEEDS_UPDATE -> MainButton("Abrir la tienda") { open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata"))) }
            HealthStatus.READY, HealthStatus.UNAVAILABLE -> Unit
        }
        if (status == HealthStatus.READY || status == HealthStatus.PARTIAL) {
            LinkButton("Abrir Health Connect") { open(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
        }
    }
}

@Composable
fun SettingsScreen(model: GameViewModel, save: Save, modifier: Modifier) {
    val status by model.healthStatus.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        status?.let { HealthCard(it, model::refreshSoon) }
        if (BuildConfig.DEBUG) Card("Herramientas de prueba") {
            Muted("Solo salen en esta versión de pruebas. Cambian tu partida.")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Body("Usar datos de salud inventados", Modifier.weight(1f))
                Toggle(save.madeUpHealth, onChange = model::setMadeUpHealth, Modifier.semantics { contentDescription = "Usar datos de salud inventados" })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideButton("Adelantar 8 horas") { model.skipHours(8) }
                SideButton("Una semana") { model.skipHours(24 * 7) }
            }
            if (save.clockOffset > 0) Muted("El reloj del juego va ${save.clockOffset / 3_600_000} horas por delante. Se corrige al empezar de nuevo.")
        }
        Card("Privacidad") { PrivacyText() }
        Card("Partida") {
            SideButton("Empezar de nuevo") { confirm = true }
            Muted("Andanza ${BuildConfig.VERSION_NAME}. Software libre con licencia GPL-3.0 o posterior. Letras: Press Start 2P y VT323, con licencia OFL 1.1.")
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("¿Empezar de nuevo?") },
        text = { Text("Se borran el héroe, el poblado y la crónica de este teléfono. No se puede deshacer.") },
        confirmButton = { TextButton(onClick = { confirm = false; model.restart() }) { Text("Borrar y empezar") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } },
    )
}

/** El mismo contenido que PRIVACY.md. Si cambia uno, hay que cambiar el otro. */
@Composable
fun PrivacyText(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Body("Andanza lee cuatro datos de Health Connect y los usa solo para el juego:")
        Body("Pasos: suben los atributos y dan energía al héroe.")
        Body("Pisos subidos: suben la fuerza.")
        Body("Entrenamientos (tipo y duración): suben atributos y dan energía.")
        Body("Sueño (duración): da energía.")
        Body("Si conectas Urdimbre, el juego lee de ella cuántas tareas tocaban y cuántas hiciste cada día, por nivel, y si descansabas. Nunca sus nombres. Si en Urdimbre eliges compartir alguna etiqueta, también lee su nombre y cuántas veces la cumpliste. A cambio, Urdimbre puede leer el nombre y el nivel de tu héroe y el tamaño del poblado, nunca tus datos de salud. Va cifrado y no sale del teléfono.")
        Body("Si conectas Hardcover, el juego lee de tu cuenta qué libros has leído, por qué página vas y cuándo los terminaste, y guarda con la partida los títulos terminados. Es lo único para lo que usa internet: pide esos datos directamente a Hardcover y no le envía nada de tu salud, de tus tareas ni de tu partida. Está apagado hasta que lo conectas.")
        Body("Tus datos de salud no salen del teléfono. No hay cuentas propias, anuncios ni estadísticas de uso. No escribe nada en Health Connect.")
        Body("Los totales diarios se guardan con la partida unos 35 días. Puedes borrarlos con «Empezar de nuevo» o desinstalando la app, retirar los permisos en Health Connect y desconectar Urdimbre en Poblado y Hardcover en Héroe.")
    }
}
