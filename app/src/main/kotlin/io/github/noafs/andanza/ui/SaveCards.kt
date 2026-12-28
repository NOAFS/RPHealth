package io.github.noafs.andanza.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import io.github.noafs.andanza.tr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.andanza.FileNews
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.backup.Backup
import io.github.noafs.andanza.backup.Cloud
import io.github.noafs.andanza.backup.CloudProblem
import io.github.noafs.andanza.backup.CloudState
import io.github.noafs.andanza.core.Engine
import java.time.LocalDate

/** «Ana, nivel 12, en Los Tejos. Guardada el lun 3 ene, 10:15.» */
private fun summary(engine: Engine, b: Backup): String {
    val game = b.save.game ?: return ""
    val who = engine.heroName(game)
    return tr(
        "$who, nivel ${engine.heroLevel(game)}, en ${engine.zoneName(game.stage)}. Guardada: ${dateText(b.savedAt)}.",
        "$who, level ${engine.heroLevel(game)}, in ${engine.zoneName(game.stage)}. Saved: ${dateText(b.savedAt)}.",
    )
}

/** Guardar y recuperar la partida. Sin partida empezada, solo recuperar. */
@Composable
fun SaveCards(model: GameViewModel, hasGame: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FileCard(model, hasGame)
        CloudCard(model, hasGame)
    }
}

@Composable
private fun FileCard(model: GameViewModel, hasGame: Boolean) {
    val news by model.file.collectAsStateWithLifecycle()
    val canGoBack by model.canGoBack.collectAsStateWithLifecycle()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) model.saveTo(it) }
    // Cada gestor de archivos llama a su manera a un JSON, así que se enseñan todos y luego se comprueba.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) model.openFrom(it) }
    Card(tr("Copia en un archivo", "Copy in a file")) {
        Body(if (hasGame) tr("Guarda la partida entera donde quieras y recupérala en este teléfono o en otro.", "Save the whole game wherever you like and bring it back on this phone or another one.") else tr("Abre el archivo que guardaste desde Ajustes.", "Open the file you saved from Settings."))
        if (hasGame) MainButton(tr("Guardar en un archivo", "Save to a file")) { create.launch("andanza-${LocalDate.now()}.json") }
        SideButton(tr("Recuperar de un archivo", "Restore from a file")) { open.launch(arrayOf("*/*")) }
        when (news) {
            FileNews.Saved -> Text(tr("Guardada.", "Saved."), style = MaterialTheme.typography.bodyMedium, color = Palette.moss)
            FileNews.NotSaved -> Problem(tr("No se ha podido guardar ahí. Prueba en otra carpeta.", "It couldn't be saved there. Try another folder."))
            FileNews.Odd -> Problem(tr("Ese archivo no es una partida de Andanza, o está dañado. No se ha cambiado nada.", "That file isn't an Andanza game, or it is damaged. Nothing has changed."))
            FileNews.TooNew -> Problem(tooNew())
            is FileNews.Found, null -> Unit
        }
        if (hasGame) Muted(tr("Lleva también tus totales diarios de salud del último mes y los títulos de tus libros, así que guárdala en un sitio de confianza.", "It also holds your daily health totals from the last month and your book titles, so keep it somewhere you trust."))
        if (canGoBack) LinkButton(tr("Volver a la partida de antes de recuperar", "Go back to the game from before restoring")) { model.goBack() }
    }
    (news as? FileNews.Found)?.let { found ->
        AlertDialog(
            onDismissRequest = model::dismissFile,
            title = { Text(tr("¿Recuperar esta partida?", "Restore this game?")) },
            text = { Text(summary(model.engine, found.backup) + if (hasGame) tr(" Sustituye a la que tienes ahora. Podrás volver a ella desde Ajustes.", " It replaces the one you have now. You can go back to it from Settings.") else "") },
            confirmButton = { TextButton(onClick = { model.restoreFile(found.backup) }) { Text(tr("Recuperar", "Restore")) } },
            dismissButton = { TextButton(onClick = model::dismissFile) { Text(tr("Cancelar", "Cancel")) } },
        )
    }
}

@Composable
private fun CloudCard(model: GameViewModel, hasGame: Boolean) {
    val state by model.cloud.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun open(page: String) = try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page))) } catch (_: ActivityNotFoundException) { }
    // El navegador se abre solo una vez, justo después de pedirlo.
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) {
        val now = state
        if (asked && now is CloudState.Waiting) { asked = false; open(now.page) }
    }
    // Aquí y no en el formulario, que desaparece mientras se prueba: si falla, no hay que escribirlo otra vez.
    val address = rememberSaveable { mutableStateOf("") }
    val user = rememberSaveable { mutableStateOf("") }
    val folder = rememberSaveable { mutableStateOf(Cloud.FOLDER) }
    val other = rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    Card(tr("Copia en tu nube", "Copy in your cloud")) {
        when (val now = state) {
            is CloudState.Off -> CloudForm(model, hasGame, now.problem, address, user, folder, other) { asked = true; model.askNextcloud(address.value, folder.value) }
            CloudState.Busy -> Body(tr("Probando la conexión...", "Checking the connection..."))
            is CloudState.Waiting -> {
                Body(tr("Da permiso a Andanza en la página de tu Nextcloud que se ha abierto en el navegador y vuelve aquí.", "Give Andanza access on the page of your Nextcloud that opened in the browser, then come back here."))
                Muted(tr("Pulsa «Conceder acceso» una sola vez. Si aun así la página da un aviso, vuelve igualmente: aquí verás si ha funcionado.", "Press “Grant access” only once. If the page still shows a warning, come back anyway: you will see here whether it worked."))
                MainButton(tr("Abrir la página otra vez", "Open the page again")) { open(now.page) }
                LinkButton(tr("Cancelar", "Cancel"), model::cancelNextcloud)
            }
            is CloudState.Choosing -> {
                Body(tr("En tu nube hay otra partida:", "There is another game in your cloud:"))
                Body(summary(model.engine, now.found))
                MainButton(tr("Traer la de la nube", "Bring the cloud one")) { model.takeCloud(now.found) }
                if (hasGame) {
                    SideButton(tr("Quedarme con la de este teléfono", "Keep the one on this phone")) { model.keepMine() }
                    Muted(tr("La que no elijas deja de usarse. Si traes la de la nube, puedes volver a la de este teléfono; si te quedas con la del teléfono, la de la nube se sustituye.", "The one you don't choose is no longer used. If you bring the cloud one, you can go back to the one on this phone; if you keep the phone's, the cloud one is replaced."))
                }
                LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
            }
            is CloudState.Connected -> {
                now.problem?.let { Problem(problemText(it)) }
                Body(now.savedAt?.let { tr("Última copia: ${dateText(it)}.", "Last copy: ${dateText(it)}.") } ?: tr("Conectada. Aún no hay copia de esta partida.", "Connected. There is no copy of this game yet."))
                Body(if (now.folder.isEmpty()) tr("Se guarda en la carpeta principal.", "It is saved in the main folder.") else tr("Carpeta: ${now.folder}", "Folder: ${now.folder}"))
                Muted(tr("Se guarda sola al abrir el juego y cada media hora mientras lo tienes abierto.", "It saves by itself when you open the game and every half hour while it is open."))
                if (hasGame) SideButton(tr("Guardar ahora", "Save now")) { model.saveToCloud() }
                if (moving) MoveBox(now.folder, onClose = { moving = false }, onMove = model::moveCloud)
                else LinkButton(tr("Cambiar de carpeta", "Change folder")) { moving = true }
                LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
            }
        }
    }
}

@Composable
private fun CloudForm(model: GameViewModel, hasGame: Boolean, problem: CloudProblem?, addressState: MutableState<String>, userState: MutableState<String>, folderState: MutableState<String>, otherState: MutableState<Boolean>, onNextcloud: () -> Unit) {
    var other by otherState
    var address by addressState
    var user by userState
    var folder by folderState
    // La contraseña no se guarda con el estado de la pantalla, que Android escribe fuera del juego.
    var password by remember { mutableStateOf("") }
    problem?.let { Problem(if (it == CloudProblem.NOT_FOUND && !hasGame) tr("No hay ninguna partida guardada en esa dirección y carpeta.", "There is no saved game at that address and folder.") else firstProblemText(it)) }
    if (other) {
        Body(tr("Pon la dirección de una carpeta de tu servidor WebDAV.", "Enter the address of a folder on your WebDAV server."))
        Field(address, tr("Dirección de la carpeta", "Folder address"), KeyboardType.Uri) { address = it }
        Field(user, tr("Usuario", "User"), KeyboardType.Email) { user = it }
        Field(password, tr("Contraseña", "Password"), KeyboardType.Password) { password = it }
        MainButton(tr("Conectar la nube", "Connect the cloud"), enabled = address.isNotBlank() && user.isNotBlank() && password.isNotBlank()) { model.connectCloud(address, user, password) }
        LinkButton(tr("Tengo Nextcloud", "I have Nextcloud")) { other = false }
    } else {
        Body(tr("Pon la dirección de tu Nextcloud y da permiso en el navegador. El juego no ve tu contraseña.", "Enter the address of your Nextcloud and give access in the browser. The game never sees your password."))
        Field(address, tr("Dirección de tu Nextcloud", "Address of your Nextcloud"), KeyboardType.Uri) { address = it }
        FolderField(folder) { folder = it }
        MainButton(tr("Conectar con Nextcloud", "Connect to Nextcloud"), enabled = address.isNotBlank(), onClick = onNextcloud)
        LinkButton(tr("Uso otro servidor WebDAV", "I use another WebDAV server")) { other = true }
    }
    Muted(tr("La copia lleva la partida entera, también tus totales diarios de salud del último mes, y va directa a tu servidor.", "The copy holds the whole game, including your daily health totals from the last month, and goes straight to your server."))
}

@Composable
private fun MoveBox(folder: String, onClose: () -> Unit, onMove: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf(folder.ifEmpty { Cloud.FOLDER }) }
    FolderField(typed) { typed = it }
    Muted(tr("La copia que ya tienes se mueve allí. Si la carpeta no existe, se crea.", "The copy you already have is moved there. If the folder doesn't exist, it is created."))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SideButton(tr("Mover", "Move")) { onClose(); onMove(typed) }
        TextButton(onClick = onClose) { Text(tr("Cancelar", "Cancel")) }
    }
}

@Composable
private fun FolderField(value: String, onChange: (String) -> Unit) {
    Field(value, tr("Carpeta", "Folder"), KeyboardType.Text, onChange)
    Muted(tr("Puede ir dentro de otra, como Juegos/Andanza. Vacía, es la carpeta principal.", "It can be inside another one, like Games/Andanza. If empty, it is the main folder."))
}

@Composable
private fun Field(value: String, label: String, type: KeyboardType, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = pixelCorners,
    visualTransformation = if (type == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
)

@Composable
private fun Problem(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.clay)

private fun tooNew() = tr("Esa partida es de una versión más nueva del juego. Actualiza este teléfono primero.", "That game comes from a newer version of Andanza. Update this phone first.")

/** Al conectar por primera vez no hay nada que se vaya a probar más tarde. */
private fun firstProblemText(p: CloudProblem) = when (p) {
    CloudProblem.OFFLINE -> tr("No se ha podido llegar a tu servidor. Comprueba la dirección y la conexión, y vuelve a probar.", "Couldn't reach your server. Check the address and your connection, then try again.")
    CloudProblem.LATER -> tr("Tu servidor no puede contestar ahora. Vuelve a probar en un rato.", "Your server can't answer right now. Try again in a while.")
    else -> problemText(p)
}

private fun problemText(p: CloudProblem) = when (p) {
    CloudProblem.OFFLINE -> tr("No hay conexión con tu servidor. Se probará más tarde y no se pierde nada.", "Can't reach your server. It will try again later and nothing is lost.")
    CloudProblem.INSECURE -> tr("La dirección tiene que empezar por https. Sin cifrar, cualquiera en tu red vería la contraseña.", "The address has to start with https. Without encryption, anyone on your network could see the password.")
    CloudProblem.BAD_ADDRESS -> tr("Esa dirección no está bien escrita.", "That address isn't written correctly.")
    CloudProblem.BAD_KEY -> tr("El servidor no acepta ese usuario y contraseña.", "The server doesn't accept that user and password.")
    CloudProblem.NOT_FOUND -> tr("Ahí no se puede guardar. Revisa la dirección: tiene que ser una carpeta que ya exista.", "It can't be saved there. Check the address: it has to be a folder that already exists.")
    CloudProblem.FULL -> tr("En tu nube no queda sitio.", "Your cloud is full.")
    CloudProblem.TOO_NEW -> tooNew()
    CloudProblem.LATER -> tr("Tu servidor no puede contestar ahora. Se probará más tarde.", "Your server can't answer right now. It will try again later.")
    CloudProblem.LOST_KEY -> tr("Este teléfono ya no puede leer la contraseña guardada. Desconecta y conecta otra vez.", "This phone can no longer read the saved password. Disconnect and connect again.")
    CloudProblem.NOT_NEXTCLOUD -> tr("En esa dirección no contesta un Nextcloud. Revísala o usa la opción de otro servidor WebDAV.", "No Nextcloud answers at that address. Check it or use the option for another WebDAV server.")
    CloudProblem.BAD_FOLDER -> tr("Esa carpeta no se puede usar. Prueba con un nombre sencillo, como Andanza.", "That folder can't be used. Try a simple name, like Andanza.")
    CloudProblem.EXPIRED -> tr("El permiso ha caducado sin aceptarse. Vuelve a conectar.", "The request expired before it was accepted. Connect again.")
}
