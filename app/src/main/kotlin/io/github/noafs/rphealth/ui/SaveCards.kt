package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.BuildConfig
import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.backup.Passwords
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.padding
import android.os.PersistableBundle
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import io.github.noafs.rphealth.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import io.github.noafs.rphealth.FileNews
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.backup.Backup
import io.github.noafs.rphealth.backup.Cloud
import io.github.noafs.rphealth.backup.CloudProblem
import io.github.noafs.rphealth.backup.CloudState
import io.github.noafs.rphealth.backup.CopyDays
import io.github.noafs.rphealth.core.Engine
import java.time.LocalDate

/** «Ana, nivel 12, en Los Tejos. Guardada el lun 3 ene, 10:15.» */
private fun summary(engine: Engine, b: Backup): String {
    val game = b.save.game ?: return ""
    val who = game.heroName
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
    val save by model.save.collectAsStateWithLifecycle()
    val cloud by model.cloud.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { if (it != null) model.saveTo(it) }
    // Cada gestor de archivos llama a su manera a un archivo que no conoce, así que se enseñan todos y luego se comprueba.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) model.openFrom(it) }
    Card(tr("Copia en un archivo", "Copy in a file")) {
        Body(if (hasGame) tr("Guarda la partida entera donde quieras y recupérala en este teléfono o en otro.", "Save the whole game wherever you like and bring it back on this phone or another one.") else tr("Abre el archivo que guardaste desde Ajustes.", "Open the file you saved from Settings."))
        if (hasGame && save?.isInFile == false && cloud is CloudState.Off) {
            Text(tr("Esta partida solo está en este teléfono: si lo pierdes, se pierde con él. Guárdala aquí o conecta tu nube.", "This game is only on this phone: if you lose it, the game goes with it. Save it here or connect your cloud."), style = MaterialTheme.typography.bodyMedium, color = Palette.clay)
        }
        if (creating) {
            CreatePassword(tr("Elegir dónde guardarla", "Choose where to save it"), tr("Esta contraseña abre la copia. Hará falta para recuperar la partida.", "This password opens the copy. You will need it to restore the game.")) { password ->
                creating = false
                model.useForFile(password)
                create.launch("rphealth-${if (BuildConfig.DEBUG) "debug-" else ""}${LocalDate.now()}.rphealth")
            }
            LinkButton(tr("Cancelar", "Cancel")) { creating = false }
        } else {
            if (hasGame) MainButton(tr("Guardar en un archivo", "Save to a file")) { model.dismissFile(); creating = true }
            SideButton(tr("Recuperar de un archivo", "Restore from a file")) { open.launch(arrayOf("*/*")) }
        }
        when (val now = news) {
            FileNews.Saved -> Text(tr("Guardada.", "Saved."), style = MaterialTheme.typography.bodyMedium, color = Palette.moss)
            FileNews.NotSaved -> Problem(tr("No se ha podido guardar ahí. Prueba en otra carpeta.", "It couldn't be saved there. Try another folder."))
            FileNews.Odd -> Problem(tr("Ese archivo no es una copia que este juego pueda leer, o está dañado. No se ha cambiado nada.", "That file isn't a copy this game can read, or it is damaged. Nothing has changed."))
            FileNews.Working -> Body(tr("Un momento...", "One moment..."))
            FileNews.TooNew -> Problem(tooNew())
            is FileNews.Locked -> {
                if (now.wrong) Problem(wrongPassword())
                var password by remember { mutableStateOf("") }
                Field(password, tr("Contraseña de la copia", "Password of the copy"), KeyboardType.Password) { password = it }
                MainButton(tr("Abrir la copia", "Open the copy"), enabled = password.isNotBlank()) { model.unlockFile(password) }
                LinkButton(tr("Cancelar", "Cancel"), model::dismissFile)
            }
            is FileNews.Found, null -> Unit
        }
        if (hasGame) Muted(tr("Lleva también tus totales diarios de salud de las últimas diez semanas y los títulos de tus libros. Va cifrada: sin la contraseña no se puede abrir.", "It also holds your daily health totals from the last ten weeks and your book titles. It is encrypted: without the password it can't be opened."))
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
    val other = rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var changing by rememberSaveable { mutableStateOf(false) }
    Card(tr("Copia en tu nube", "Copy in your cloud")) {
        when (val now = state) {
            is CloudState.Off -> CloudForm(model, now.problem, address, user, other) { asked = true; model.askNextcloud(address.value) }
            CloudState.Busy -> Body(tr("Hablando con tu servidor...", "Talking to your server..."))
            is CloudState.Waiting -> {
                Body(tr("Da permiso a RPHealth en la página de tu Nextcloud que se ha abierto en el navegador y vuelve aquí.", "Give RPHealth access on the page of your Nextcloud that opened in the browser, then come back here."))
                Muted(tr("Pulsa «Conceder acceso» una sola vez. Si aun así la página da un aviso, vuelve igualmente: aquí verás si ha funcionado.", "Press “Grant access” only once. If the page still shows a warning, come back anyway: you will see here whether it worked."))
                MainButton(tr("Abrir la página otra vez", "Open the page again")) { open(now.page) }
                LinkButton(tr("Cancelar", "Cancel"), model::cancelNextcloud)
            }
            is CloudState.Placing -> {
                Body(if (hasGame) tr("Conectada. Elige dónde se guarda la copia.", "Connected. Choose where the copy is kept.") else tr("Conectada. Entra en la carpeta donde está tu copia y tócala.", "Connected. Go into the folder that has your copy and tap it."))
                now.problem?.let { Problem(if (it == CloudProblem.NOT_FOUND && !hasGame) tr("En esa carpeta no hay ninguna copia con ese nombre.", "There is no copy with that name in that folder.") else firstProblemText(it)) }
                PlaceBox(model, "", tr(Cloud.NAME, Cloud.NAME_EN), if (hasGame) tr("Guardar aquí", "Save here") else tr("Recuperar esta copia", "Restore this copy"), model::placeCloud)
                LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
            }
            CloudState.NeedsPassword -> {
                CreatePassword(tr("Empezar a hacer copias", "Start making copies"), tr("Esta contraseña cifra las copias antes de que salgan del teléfono. Hará falta para recuperar la partida.", "This password encrypts the copies before they leave the phone. You will need it to restore the game."), model::setCloudPassword)
                LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
            }
            is CloudState.Locked -> {
                if (!now.copies.canLeave) Body(tr("En tu nube hay otra copia. Escribe su contraseña para ver qué partida es.", "There is another copy in your cloud. Enter its password to see which game it is."))
                DayPicker(model, now.copies)
                if (now.wrong) Problem(wrongPassword())
                now.problem?.let { Problem(problemText(it)) }
                var password by remember { mutableStateOf("") }
                Field(password, tr("Contraseña de la copia", "Password of the copy"), KeyboardType.Password) { password = it }
                MainButton(tr("Abrir la copia", "Open the copy"), enabled = password.isNotBlank()) { model.unlockCloud(password) }
                if (now.copies.canLeave) LinkButton(tr("Cancelar", "Cancel"), model::leaveCloudDays)
                else {
                    if (hasGame) {
                        SideButton(tr("Quedarme con la de este teléfono", "Keep the one on this phone")) { model.keepMine() }
                        Muted(keepText())
                    }
                    LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
                }
            }
            is CloudState.Choosing -> {
                if (!now.copies.canLeave) Body(tr("En tu nube hay otra partida:", "There is another game in your cloud:"))
                DayPicker(model, now.copies)
                Body(summary(model.engine, now.found))
                MainButton(tr("Traer la de la nube", "Bring the cloud one")) { model.takeCloud(now.found) }
                if (hasGame) Muted(tr("Si la traes, sustituye a la de este teléfono y pasa a ser la copia de hoy. Podrás volver a la de ahora desde Ajustes.", "If you bring it, it replaces the one on this phone and becomes today's copy. You can go back to the current one from Settings."))
                if (now.copies.canLeave) LinkButton(tr("Cancelar", "Cancel"), model::leaveCloudDays)
                else {
                    if (hasGame) {
                        SideButton(tr("Quedarme con la de este teléfono", "Keep the one on this phone")) { model.keepMine() }
                        Muted(keepText())
                    }
                    LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
                }
            }
            is CloudState.Connected -> {
                now.problem?.let { Problem(problemText(it)) }
                Body(now.savedAt?.let { tr("Última copia: ${dateText(it)}.", "Last copy: ${dateText(it)}.") } ?: tr("Conectada. Aún no hay copia de esta partida.", "Connected. There is no copy of this game yet."))
                Body(tr("Carpeta: ${folderText(now.folder)}\nNombre: ${now.name}", "Folder: ${folderText(now.folder)}\nName: ${now.name}"))
                Muted(tr("Se guarda sola al abrir el juego y cada media hora mientras lo tienes abierto. Hay un archivo por día, con la fecha detrás del nombre, y se quedan los ${Cloud.KEPT} últimos.", "It saves by itself when you open the game and every half hour while it is open. There is one file per day, with the date after the name, and the last ${Cloud.KEPT} are kept."))
                if (hasGame) SideButton(tr("Guardar ahora", "Save now")) { model.saveToCloud() }
                if (now.savedAt != null) LinkButton(tr("Volver a un día guardado", "Go back to a saved day"), model::lookBack)
                if (moving) {
                    PlaceBox(model, now.folder, now.name, tr("Mover las copias aquí", "Move the copies here")) { folder, name -> moving = false; model.moveCloud(folder, name) }
                    LinkButton(tr("Cancelar", "Cancel")) { moving = false }
                } else LinkButton(tr("Cambiar de carpeta o de nombre", "Change the folder or the name")) { moving = true }
                if (changing) {
                    CreatePassword(tr("Cambiar la contraseña", "Change the password"), tr("Abrirá las copias que se hagan desde ahora. Las anteriores se siguen abriendo con la de antes.", "It will open the copies made from now on. The earlier ones still open with the one before.")) { changing = false; model.setCloudPassword(it) }
                    LinkButton(tr("Cancelar", "Cancel")) { changing = false }
                } else if (hasGame) LinkButton(tr("Cambiar la contraseña de las copias", "Change the password of the copies")) { changing = true }
                LinkButton(tr("Desconectar", "Disconnect"), model::disconnectCloud)
            }
        }
    }
}

@Composable
private fun CloudForm(model: GameViewModel, problem: CloudProblem?, addressState: MutableState<String>, userState: MutableState<String>, otherState: MutableState<Boolean>, onNextcloud: () -> Unit) {
    var other by otherState
    var address by addressState
    var user by userState
    // La contraseña no se guarda con el estado de la pantalla, que Android escribe fuera del juego.
    var password by remember { mutableStateOf("") }
    problem?.let { Problem(firstProblemText(it)) }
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
        MainButton(tr("Conectar con Nextcloud", "Connect to Nextcloud"), enabled = address.isNotBlank(), onClick = onNextcloud)
        LinkButton(tr("Uso otro servidor WebDAV", "I use another WebDAV server")) { other = true }
    }
    Muted(tr("La copia lleva la partida entera, también tus totales diarios de salud de las últimas diez semanas, y va directa a tu servidor, cifrada con una contraseña que eliges tú.", "The copy holds the whole game, including your daily health totals from the last ten weeks, and goes straight to your server, encrypted with a password you choose."))
}

private fun keepText() = tr("Si te quedas con la de este teléfono, pasa a ser la copia de hoy y sustituye a la que haya de hoy. Las de otros días no se tocan hasta que haya más de ${Cloud.KEPT}.", "If you keep the one on this phone, it becomes today's copy and replaces any other from today. Those from other days are left alone until there are more than ${Cloud.KEPT}.")

/** De qué día es la copia que se va a abrir, cuando hay varias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayPicker(model: GameViewModel, copies: CopyDays) {
    if (copies.all.isEmpty() || copies.all.size == 1 && !copies.canLeave) return
    Body(tr("Elige el día:", "Choose the day:"))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        copies.all.reversed().forEach { day -> Choice(dayText(day), day == copies.day) { if (day != copies.day) model.pickCloudDay(day) } }
    }
}

private fun folderText(folder: String) = if (folder.isEmpty()) tr("la principal", "the main one") else folder.replace("/", " / ")

/** Se recorren las carpetas del servidor tocándolas, y solo se escribe el nombre de la copia. */
@Composable
private fun PlaceBox(model: GameViewModel, folder: String, name: String, action: String, onChoose: (String, String) -> Unit) {
    val here by model.browsing.collectAsStateWithLifecycle()
    var typed by rememberSaveable { mutableStateOf(name) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var newFolder by rememberSaveable { mutableStateOf(Cloud.FOLDER) }
    // Al girar el teléfono se sigue por donde iba.
    var hasStarted by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!hasStarted || here.list == null) model.browseCloud(if (hasStarted) here.folder else folder); hasStarted = true }
    fun up() = model.browseCloud(here.folder.substringBeforeLast('/', ""))
    BackHandler(enabled = here.folder.isNotEmpty(), onBack = ::up)

    Body(tr("Carpeta: ${folderText(here.folder)}", "Folder: ${folderText(here.folder)}"))
    if (here.folder.isNotEmpty()) FolderRow("↑", tr("Volver a la carpeta de antes", "Back to the previous folder"), onClick = ::up)
    here.problem?.let {
        Problem(firstProblemText(it))
        LinkButton(tr("Volver a mirar", "Look again")) { model.browseCloud(here.folder) }
    }
    val list = here.list
    if (list == null) {
        if (here.problem == null) Body(tr("Mirando qué hay...", "Looking inside..."))
    } else {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
            items(list.copies) { copy -> FolderRow("•", tr("Copia: $copy", "Copy: $copy"), isChosen = copy == typed) { typed = copy } }
            items(list.folders) { inside -> FolderRow("▸", inside) { model.browseCloud("${here.folder}/$inside".trimStart('/')) } }
        }
        if (list.folders.isEmpty()) Muted(tr("Dentro no hay más carpetas.", "There are no more folders inside."))
        if (creating) {
            Field(newFolder, tr("Nombre de la carpeta nueva", "Name of the new folder"), KeyboardType.Text) { newFolder = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SideButton(tr("Crear y entrar", "Create and open"), enabled = newFolder.isNotBlank()) { creating = false; model.createCloudFolder(newFolder) }
                TextButton(onClick = { creating = false }) { Text(tr("Dejarlo", "Never mind")) }
            }
        } else LinkButton(tr("Crear una carpeta aquí", "Create a folder here")) { creating = true }
    }
    Field(typed, tr("Nombre de la copia", "Name of the copy"), KeyboardType.Text) { typed = it }
    MainButton(action, enabled = list != null && typed.isNotBlank()) { onChoose(here.folder, typed) }
}

@Composable
private fun FolderRow(mark: String, text: String, isChosen: Boolean = false, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(mark, Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.bodyLarge, color = Palette.ochre)
    Text(text, style = MaterialTheme.typography.bodyLarge, color = if (isChosen) Palette.ochre else Color.Unspecified)
}

@Composable
private fun Field(value: String, label: String, type: KeyboardType, isHidden: Boolean = type == KeyboardType.Password, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = pixelCorners,
    visualTransformation = if (isHidden) PasswordVisualTransformation() else VisualTransformation.None,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = type),
)

/** Propone una contraseña y se asegura de que quede apuntada, porque nadie puede recuperarla. */
@Composable
private fun CreatePassword(action: String, hint: String, use: (String) -> Unit) {
    val context = LocalContext.current
    // Nada de esto se guarda con el estado de la pantalla, que Android escribe fuera del juego.
    var isOwn by remember { mutableStateOf(false) }
    var suggested by remember { mutableStateOf(Passwords.suggest(language)) }
    var own by remember { mutableStateOf("") }
    var isWritten by remember { mutableStateOf(false) }
    val password = if (isOwn) own.trim() else suggested
    Body(hint)
    if (isOwn) {
        Field(own, tr("Contraseña de las copias", "Password of the copies"), KeyboardType.Password, isHidden = false) { own = it }
        if (own.isNotEmpty() && !Passwords.isAcceptable(own)) Muted(tr("Muy corta: usa al menos 12 letras variadas.", "Too short: use at least 12 varied characters."))
    } else {
        SelectionContainer { Text(suggested, style = MaterialTheme.typography.bodyLarge, color = Palette.ochre) }
        LinkButton(tr("Proponer otra", "Suggest another")) { suggested = Passwords.suggest(language); isWritten = false }
    }
    SideButton(tr("Copiar la contraseña", "Copy the password"), enabled = password.isNotEmpty()) { copySecret(context, password) }
    LinkButton(if (isOwn) tr("Usar una propuesta", "Use a suggested one") else tr("Escribir la mía", "Write my own")) { isOwn = !isOwn; isWritten = false }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val text = tr("La he apuntado", "I have written it down")
        Column(Modifier.weight(1f).padding(end = 12.dp)) { Body(text); Muted(tr("Nadie puede recuperarla, tampoco el juego.", "Nobody can recover it, not even the game.")) }
        Toggle(isWritten, onChange = { isWritten = it }, Modifier.semantics { contentDescription = text })
    }
    MainButton(action, enabled = isWritten && Passwords.isAcceptable(password)) { use(password) }
}

/** Android 13 y los siguientes no la enseñan al copiarla. */
private fun copySecret(context: Context, text: String) {
    val clip = ClipData.newPlainText("RPHealth", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}

@Composable
private fun Problem(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.clay)

private fun wrongPassword() = tr("Esa no es la contraseña de esta copia.", "That isn't the password of this copy.")

private fun tooNew() = tr("Esa partida es de una versión más nueva del juego. Actualiza este teléfono primero.", "That game comes from a newer version of RPHealth. Update this phone first.")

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
    CloudProblem.BAD_FOLDER -> tr("Ahí o con ese nombre no se puede guardar. Prueba en otra carpeta o con un nombre sencillo.", "It can't be saved there or with that name. Try another folder or a simple name.")
    CloudProblem.DAMAGED -> tr("Esa copia está dañada o es de una versión que este juego ya no lee.", "That copy is damaged or comes from a version this game no longer reads.")
    CloudProblem.GONE -> tr("Esa copia ya no está en tu nube.", "That copy is no longer in your cloud.")
    CloudProblem.EXPIRED -> tr("El permiso ha caducado sin aceptarse. Vuelve a conectar.", "The request expired before it was accepted. Connect again.")
}
