package io.github.noafs.rphealth.backup

import android.util.Log
import io.github.noafs.rphealth.data.Save
import io.github.noafs.rphealth.link.Vault
import io.github.noafs.rphealth.net.Coded
import io.github.noafs.rphealth.net.Diary
import io.github.noafs.rphealth.net.http
import io.github.noafs.rphealth.net.request
import io.github.noafs.rphealth.reading.RealWeb
import io.github.noafs.rphealth.reading.Web
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URISyntaxException
import java.net.URLEncoder
import java.security.GeneralSecurityException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Un archivo del servidor, tal cual. */
class DavAnswer(override val code: Int, val bytes: ByteArray = ByteArray(0)) : Coded

interface Dav {
    /** Lee (sin [body]) o escribe un archivo de un servidor WebDAV. */
    @Throws(IOException::class)
    fun call(url: String, user: String, password: String, body: ByteArray?): DavAnswer

    /** Lo demás: mirar qué hay en una carpeta, crearla, mover a [destination] sin pisar nada o borrar. */
    @Throws(IOException::class)
    fun send(method: String, url: String, user: String, password: String, destination: String? = null): DavAnswer
}

object RealDav : Dav {
    override fun call(url: String, user: String, password: String, body: ByteArray?): DavAnswer {
        val request = request(url).header("Authorization", Credentials.basic(user, password, Charsets.UTF_8))
        if (body != null) request.put(body.toRequestBody("application/octet-stream".toMediaType()))
        return http.newCall(request.build()).execute().use { DavAnswer(it.code, if (body == null && it.code == 200) it.body.byteStream().use(::readLimited) else ByteArray(0)) }
    }

    override fun send(method: String, url: String, user: String, password: String, destination: String?): DavAnswer {
        val request = request(url).header("Authorization", Credentials.basic(user, password, Charsets.UTF_8)).header("OCS-APIRequest", "true")
        if (method == "PROPFIND") request.header("Depth", "1").method(method, WHAT_IS_IT.toRequestBody("application/xml".toMediaType())) else request.method(method, null)
        if (destination != null) request.header("Destination", destination).header("Overwrite", "F")
        return http.newCall(request.build()).execute().use { DavAnswer(it.code, if (it.code == 207) it.body.byteStream().use(::readLimited) else ByteArray(0)) }
    }

    private const val WHAT_IS_IT = """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><resourcetype/></prop></propfind>"""
}

/** Lee hasta [Backup.MAX_BYTES]; algo más grande no es una partida. */
fun readLimited(from: InputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = from.read(buffer)
        if (n < 0) return out.toByteArray()
        out.write(buffer, 0, n)
        if (out.size() > Backup.MAX_BYTES) throw IOException("Demasiado grande")
    }
}

enum class CloudProblem { OFFLINE, INSECURE, BAD_ADDRESS, BAD_KEY, NOT_FOUND, FULL, TOO_NEW, LATER, LOST_KEY, NOT_NEXTCLOUD, EXPIRED, BAD_FOLDER, DAMAGED }

sealed interface CloudState {
    data class Off(val problem: CloudProblem? = null) : CloudState
    data object Busy : CloudState

    /** Hay que dar permiso en [page], que es del Nextcloud de la persona. */
    data class Waiting(val page: String) : CloudState

    /** Ya hay permiso, y falta elegir la carpeta y el nombre de la copia. */
    data class Placing(val problem: CloudProblem? = null) : CloudState

    /** Falta elegir la contraseña de las copias. */
    data object NeedsPassword : CloudState

    /** En la nube hay una copia que no subió este teléfono, y sin su contraseña no se sabe qué lleva. */
    data class Locked(val wrong: Boolean = false, val problem: CloudProblem? = null) : CloudState

    /** Ya abierta, decide la persona cuál se queda. */
    data class Choosing(val found: Backup) : CloudState

    /** [savedAt] es null mientras no se haya guardado nada. [folder] vacía es la raíz. */
    data class Connected(val savedAt: Long?, val problem: CloudProblem? = null, val folder: String = "", val name: String = Cloud.NAME) : CloudState
}

/**
 * La copia en Nextcloud o en cualquier WebDAV: un solo archivo, con la carpeta y el nombre que se elijan. Va cifrada con una
 * contraseña que no se guarda en ningún sitio.
 */
class Cloud(
    private val vault: Vault,
    private val dav: Dav = RealDav,
    private val web: Web = RealWeb,
    /** Lo que hay que subir, y cómo leer lo que baja. */
    private val current: suspend () -> Save?,
    private val read: (String) -> BackupReading,
    private val sealer: Sealer = Sealer(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    /** Apunta cada paso en el registro de pruebas. Nunca direcciones, claves ni nada de la partida. */
    private val note: (String) -> Unit = {},
) {
    /**
     * [password] es la del servidor; la de las copias no está, solo [lock]. [server] solo está si la primera la dio Nextcloud al
     * juego: sirve para devolverla. [folder] es null mientras no se elija. [lastHash] es la huella de lo último que subió este teléfono.
     */
    @Serializable
    private data class Account(val base: String, val user: String, val password: String, val lastHash: String? = null, val savedAt: Long? = null, val server: String? = null, val folder: String? = null, val name: String = NAME, val lock: CopyLock? = null) {
        val file get() = at(listOf(folder.orEmpty(), name + ENDING).filter { it.isNotEmpty() }.joinToString("/"))
        fun folderAt(folder: String) = at(folder).trimEnd('/') + "/"
        private fun at(path: String) = (listOf(base) + path.split('/').filter { it.isNotEmpty() }.map { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }).joinToString("/")
    }

    /** Un permiso pedido en el navegador. Se guarda porque Android puede cerrar el juego mientras tanto. */
    @Serializable
    private data class Login(val server: String, val page: String, val poll: String, val token: String, val since: Long)

    /** Lo que hay en [vault]: un permiso a medias o una cuenta. */
    @Serializable
    private data class Kept(val login: Login? = null, val account: Account? = null)

    /** La copia ajena de [CloudState.Locked] y [CloudState.Choosing]. [lock] se sabe al abrirla. */
    private class Remote(val bytes: ByteArray, val lock: CopyLock? = null)

    @Serializable
    private data class Start(val poll: Poll, val login: String)

    @Serializable
    private data class Poll(val token: String, val endpoint: String)

    @Serializable
    private data class Granted(val loginName: String, val appPassword: String)

    private class Failure(val problem: CloudProblem) : Exception(problem.name)

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val asking = Mutex()
    private var remote: Remote? = null
    private val mutableState = MutableStateFlow<CloudState>(CloudState.Off())
    val state = mutableState.asStateFlow()
    private val mutableBrowsing = MutableStateFlow(Browsing(""))

    /** La carpeta que se está mirando para elegirla. */
    val browsing = mutableBrowsing.asStateFlow()

    /** Mira si ya estaba conectada, o a la espera de un permiso. */
    suspend fun open() = locked {
        if (mutableState.value != CloudState.Off()) return@locked
        val login = pending()
        if (login != null) mutableState.value = CloudState.Waiting(login.page)
        else load()?.let { mutableState.value = connected(it) }
    }

    private fun connected(a: Account, problem: CloudProblem? = null) = if (a.folder == null) CloudState.Placing(problem) else CloudState.Connected(a.savedAt, problem, a.folder, a.name)

    /** Pide permiso al Nextcloud de [address]. La persona lo da en el navegador, y [awaitPermission] lo recoge. */
    suspend fun askNextcloud(address: String) = locked {
        mutableState.value = CloudState.Busy
        try {
            val server = serverOf(address)
            val answer = insist("pedir permiso") { web.post("$server/index.php/login/v2", FORM, "", null) }
            if (answer.code == 429 || answer.code >= 500) throw Failure(CloudProblem.LATER)
            if (answer.code != 200) throw Failure(CloudProblem.NOT_NEXTCLOUD)
            val start = parse(Start.serializer(), answer.body)
            val login = Login(server, onServer(server, start.login), onServer(server, start.poll.endpoint), start.poll.token, clock())
            keep(Kept(login = login))
            mutableState.value = CloudState.Waiting(login.page)
        } catch (e: Exception) {
            mutableState.value = CloudState.Off(problemOf(e))
        }
    }

    /** Pregunta cada poco si ya hay permiso, hasta que lo haya, caduque o se cancele. */
    suspend fun awaitPermission() {
        if (!asking.tryLock()) return
        try {
            while (mutableState.value is CloudState.Waiting) {
                locked { checkPermission() }
                if (mutableState.value is CloudState.Waiting) pause(ASK_MILLIS)
            }
        } finally {
            asking.unlock()
        }
    }

    private suspend fun checkPermission() {
        val waiting = mutableState.value as? CloudState.Waiting ?: return
        try {
            val login = pending() ?: throw Failure(CloudProblem.LOST_KEY)
            val answer = try {
                traced("mirar permiso", quiet = 404) { web.post(login.poll, FORM, "token=${URLEncoder.encode(login.token, "UTF-8")}", null) }
            } catch (_: IOException) {
                // Con el navegador delante, Android puede cortar la red un momento.
                null
            }
            if (answer?.code != 200) {
                if (clock() - login.since !in 0 until PERMISSION_MILLIS) throw Failure(CloudProblem.EXPIRED)
                return
            }
            val granted = parse(Granted.serializer(), answer.body)
            val account = Account("${login.server}/remote.php/webdav", granted.loginName, granted.appPassword, server = login.server)
            if (mutableState.value !== waiting) return giveBack(account)
            // Nextcloud solo la da una vez, así que se guarda antes de usarla.
            save(account)
            mutableState.value = connected(account)
        } catch (e: Exception) {
            vault.clear()
            mutableState.value = CloudState.Off(problemOf(e))
        }
    }

    /** Mira qué hay en [folder]. */
    suspend fun browse(folder: String) = locked {
        mutableBrowsing.value = Browsing(folder)
        mutableBrowsing.value = try {
            Browsing(folder, list(load() ?: throw Failure(CloudProblem.LOST_KEY), folder))
        } catch (e: Exception) {
            Browsing(folder, problem = problemOf(e))
        }
    }

    /** Crea una carpeta en la que se está mirando, y entra en ella. */
    suspend fun createFolder(name: String) = locked {
        val here = mutableBrowsing.value
        mutableBrowsing.value = here.copy(list = null, problem = null)
        mutableBrowsing.value = try {
            val folder = "${here.folder}/${nameOf(name)}".trimStart('/')
            val account = load() ?: throw Failure(CloudProblem.LOST_KEY)
            makeFolder(account, folder)
            Browsing(folder, list(account, folder))
        } catch (e: Exception) {
            here.copy(problem = problemOf(e))
        }
    }

    private suspend fun list(a: Account, folder: String): FolderList {
        val answer = insist("mirar carpeta") { dav.send("PROPFIND", a.folderAt(folder), a.user, a.password) }
        if (answer.code != 207) throw Failure(if (answer.code in 200..299) CloudProblem.NOT_FOUND else folderProblem(answer.code))
        return FolderList.read(answer.bytes) ?: throw Failure(CloudProblem.NOT_FOUND)
    }

    /** Elige por primera vez dónde va la copia. Si allí ya hay una, pregunta cuál se queda. */
    suspend fun place(folder: String, name: String) = locked {
        if (mutableState.value !is CloudState.Placing) return@locked
        mutableState.value = CloudState.Busy
        attempt { account ->
            val placed = account.copy(folder = folder, name = nameOf(name))
            if (current()?.game == null && download(placed) == null) throw Failure(CloudProblem.NOT_FOUND)
            placed
        }
    }

    suspend fun cancelPermission() {
        if (mutableState.value !is CloudState.Waiting) return
        mutableState.value = CloudState.Off()
        locked { if (mutableState.value == CloudState.Off()) vault.clear() }
    }

    /** Si no hay red, la persona puede retirarla en los ajustes de su Nextcloud. */
    private fun giveBack(account: Account) {
        val server = account.server ?: return
        try { traced("devolver permiso") { dav.send("DELETE", "$server/ocs/v2.php/core/apppassword", account.user, account.password) } } catch (_: IOException) { }
    }

    /** Sube la partida si se puede. Si falta la contraseña de las copias o la que hay la dejó otro, pregunta y no pisa nada. */
    private suspend fun settle(account: Account) {
        val found = download(account)
        when {
            found != null && hash(found) != account.lastHash -> { remote = Remote(found); mutableState.value = CloudState.Locked() }
            current()?.game == null -> mutableState.value = connected(account)
            account.lock == null -> mutableState.value = CloudState.NeedsPassword
            else -> upload(account, account.lock)
        }
    }

    /** Elige o cambia la contraseña de las copias y hace una. */
    suspend fun setPassword(password: String) = locked {
        val before = mutableState.value
        if (before !is CloudState.NeedsPassword && before !is CloudState.Connected) return@locked
        mutableState.value = CloudState.Busy
        attempt { it.copy(lock = sealer.lock(password)) }
    }

    /** Guarda la cuenta con el cambio y sube la partida. Si algo falla, se volverá a intentar. */
    private suspend fun attempt(change: suspend (Account) -> Account) {
        try {
            val account = change(load() ?: throw Failure(CloudProblem.LOST_KEY))
            save(account)
            settle(account)
        } catch (e: Exception) {
            val problem = problemOf(e)
            mutableState.value = runCatching { load() }.getOrNull()?.let { connected(it, problem) } ?: CloudState.Connected(null, problem)
        }
    }

    /** Abre la copia que hay en la nube, para poder decidir. */
    suspend fun unlock(password: String) = locked {
        val found = remote
        if (mutableState.value !is CloudState.Locked || found == null) return@locked
        mutableState.value = CloudState.Busy
        mutableState.value = try {
            val opened = sealer.open(password, found.bytes)
            when (val r = opened?.let { read(it.text) }) {
                null -> CloudState.Locked(wrong = true)
                is BackupReading.Ready -> { remote = Remote(found.bytes, opened.lock); CloudState.Choosing(r.backup) }
                BackupReading.TooNew -> CloudState.Locked(problem = CloudProblem.TOO_NEW)
                BackupReading.Odd -> CloudState.Locked(problem = CloudProblem.DAMAGED)
            }
        } catch (_: DamagedCopy) {
            CloudState.Locked(problem = CloudProblem.DAMAGED)
        }
    }

    /** Prueba la dirección y, si va, queda por elegir la carpeta. */
    suspend fun connect(address: String, user: String, password: String) = locked {
        mutableState.value = CloudState.Busy
        try {
            var problem = CloudProblem.NOT_FOUND
            for (base in candidates(address)) {
                val account = Account(base, user.trim(), password.trim())
                try {
                    list(account, "")
                    save(account)
                    mutableState.value = connected(account)
                    return@locked
                } catch (e: Failure) {
                    // Que la contraseña no valga dice más que no encontrar la carpeta por otro camino.
                    if (problem != CloudProblem.BAD_KEY) problem = e.problem
                }
            }
            mutableState.value = CloudState.Off(problem)
        } catch (e: Exception) {
            mutableState.value = CloudState.Off(problemOf(e))
        }
    }

    /** Sube la partida si toca. Con [force], aunque se acabe de subir. */
    suspend fun sync(force: Boolean = false) = locked {
        val now = mutableState.value as? CloudState.Connected ?: return@locked
        if (!force && now.savedAt != null && clock() - now.savedAt in 0 until EVERY_MILLIS) return@locked
        try {
            settle(load() ?: throw Failure(CloudProblem.LOST_KEY))
        } catch (e: Exception) {
            mutableState.value = now.copy(problem = problemOf(e))
        }
    }

    /** La persona se queda con la de este teléfono, que sustituye a la de la nube. No hace falta poder abrirla. */
    suspend fun keepMine() = locked {
        val found = remote
        if (mutableState.value.let { it !is CloudState.Locked && it !is CloudState.Choosing } || found == null || current()?.game == null) return@locked
        mutableState.value = CloudState.Busy
        attempt { it.copy(lastHash = hash(found.bytes), lock = it.lock ?: found.lock) }
    }

    /** La de la nube ya está puesta en este teléfono: desde ahora es también la suya, y sigue con la misma contraseña. */
    suspend fun took(found: Backup) = locked {
        val there = remote ?: return@locked
        val account = load()?.let { it.copy(lastHash = hash(there.bytes), savedAt = found.savedAt, lock = there.lock ?: it.lock) } ?: return@locked
        save(account)
        mutableState.value = connected(account)
    }

    /** Aquí ha cambiado la partida entera. Antes de pisar la de la nube habrá que preguntar. */
    suspend fun forgetCopy() = locked {
        load()?.let { save(it.copy(lastHash = null, savedAt = null)) }
        (mutableState.value as? CloudState.Connected)?.let { mutableState.value = it.copy(savedAt = null, problem = null) }
    }

    /** Guarda desde ahora en [folder] con ese nombre y lleva allí la copia que haya. Si allí ya hay otra, pregunta cuál se queda. */
    suspend fun moveTo(folder: String, name: String) = locked {
        val before = mutableState.value as? CloudState.Connected ?: return@locked
        mutableState.value = CloudState.Busy
        try {
            val account = load() ?: throw Failure(CloudProblem.LOST_KEY)
            val moved = account.copy(folder = folder, name = nameOf(name))
            val there = if (moved.file == account.file) null else download(moved)
            when {
                moved.file == account.file -> mutableState.value = before
                there != null -> { save(moved.copy(lastHash = null)); remote = Remote(there); mutableState.value = CloudState.Locked() }
                download(account) == null -> { save(moved); settle(moved) }
                else -> {
                    val code = traced("mover") { dav.send("MOVE", account.file, account.user, account.password, moved.file) }.code
                    if (code !in 200..204) throw Failure(folderProblem(code))
                    save(moved)
                    mutableState.value = connected(moved)
                }
            }
        } catch (e: Exception) {
            mutableState.value = runCatching { load() }.getOrNull()?.let { connected(it, problemOf(e)) } ?: before.copy(problem = problemOf(e))
        }
    }

    /** Rehace el camino hasta la carpeta elegida. */
    private suspend fun makeFolders(a: Account) {
        val names = a.folder.orEmpty().split('/').filter { it.isNotEmpty() }
        for (n in 1..names.size) makeFolder(a, names.take(n).joinToString("/"))
    }

    /** Una carpeta que ya existe contesta 405. */
    private suspend fun makeFolder(a: Account, folder: String) {
        val code = insist("crear carpeta") { dav.send("MKCOL", a.folderAt(folder), a.user, a.password) }.code
        if (code !in 200..299 && code != 405) throw Failure(folderProblem(code))
    }

    private fun folderProblem(code: Int) = if (code == 403) CloudProblem.BAD_FOLDER else problemOf(code)

    /** El de una carpeta o el de la copia, que puede venir con su terminación. */
    private fun nameOf(typed: String): String {
        val name = typed.trim().removeSuffix(ENDING).trim()
        if (name.isEmpty() || name.startsWith(".") || name.length > MAX_NAME || name.any { it < ' ' || it in "/\\:*?\"<>|" }) throw Failure(CloudProblem.BAD_FOLDER)
        return name
    }

    /** Olvida la cuenta. Lo guardado en la nube se queda allí. */
    suspend fun disconnect() = locked {
        runCatching { load() }.getOrNull()?.let(::giveBack)
        vault.clear()
        mutableState.value = CloudState.Off()
    }

    /** Un servidor casero o un teléfono que acaba de despertar la red pueden fallar una vez y contestar a la siguiente. */
    private suspend fun <T : Coded> insist(step: String, block: () -> T): T {
        for (wait in RETRIES) try { return traced(step, block = block) } catch (_: IOException) { pause(wait) }
        return traced(step, block = block)
    }

    /** [quiet]: el código que se repite cada poco y llenaría el registro. */
    private fun <T : Coded> traced(step: String, quiet: Int? = null, block: () -> T): T {
        val start = System.nanoTime()
        fun millis() = (System.nanoTime() - start) / 1_000_000
        return try {
            block().also { if (it.code != quiet) note("$step: ${it.code} en ${millis()} ms") }
        } catch (e: IOException) {
            note("$step: ${Diary.describe(e)} en ${millis()} ms")
            throw e
        }
    }

    private suspend fun locked(block: suspend () -> Unit) = withContext(Dispatchers.IO) { mutex.withLock { block() } }

    /** Quien usa Nextcloud suele dar la dirección de la web, y sus archivos están en otra. */
    private fun candidates(address: String): List<String> {
        val uri = secure(address)
        if (uri.query != null || uri.fragment != null) throw Failure(CloudProblem.BAD_ADDRESS)
        val full = uri.toString()
        return if ("/remote.php/" in full) listOf(full) else listOf("${full.removeSuffix("/index.php")}/remote.php/webdav", full)
    }

    private fun secure(address: String): URI {
        val typed = address.trim().trimEnd('/')
        val uri = try { URI(if ("://" in typed) typed else "https://$typed") } catch (_: URISyntaxException) { throw Failure(CloudProblem.BAD_ADDRESS) }
        if (uri.scheme.equals("http", ignoreCase = true)) throw Failure(CloudProblem.INSECURE)
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host == null || uri.userInfo != null) throw Failure(CloudProblem.BAD_ADDRESS)
        return uri
    }

    /** La gente pega lo que enseña el navegador, como .../index.php/apps/files/?dir=/ */
    private fun serverOf(address: String): String {
        val uri = secure(address)
        val folders = uri.rawPath.orEmpty().split('/').filter { it.isNotEmpty() }.takeWhile { it !in INNER_PAGES }
        return (listOf("https://${uri.rawAuthority}") + folders).joinToString("/")
    }

    /** Detrás de un proxy, muchos servidores contestan con http o con su nombre interno. De la respuesta solo vale el camino. */
    private fun onServer(server: String, answered: String): String {
        val uri = try { URI(answered) } catch (_: URISyntaxException) { throw Failure(CloudProblem.NOT_NEXTCLOUD) }
        if (uri.host == null || !uri.rawPath.orEmpty().startsWith("/")) throw Failure(CloudProblem.NOT_NEXTCLOUD)
        return "https://${URI(server).rawAuthority}${uri.rawPath}${uri.rawQuery?.let { "?$it" }.orEmpty()}"
    }

    private fun <T> parse(kind: KSerializer<T>, body: String): T = try { json.decodeFromString(kind, body) } catch (_: SerializationException) { throw Failure(CloudProblem.NOT_NEXTCLOUD) }

    /** La copia que haya, o null si no hay ninguna. */
    private suspend fun download(a: Account): ByteArray? {
        val answer = insist("leer copia") { dav.call(a.file, a.user, a.password, null) }
        return when (answer.code) {
            // Una web cualquiera también contesta 200.
            200 -> answer.bytes.also { if (!Sealer.looksRight(it)) throw Failure(CloudProblem.NOT_FOUND) }
            404 -> null
            else -> throw Failure(problemOf(answer.code))
        }
    }

    /** Guarda y vuelve a leer: hay servidores que contestan que sí a cualquier cosa. */
    private suspend fun upload(a: Account, lock: CopyLock) {
        val backup = Backup.of(current()?.takeIf { it.game != null } ?: return, clock())
        val sealed = sealer.seal(lock, backup.write())
        fun put() = dav.call(a.file, a.user, a.password, sealed)
        var code = insist("guardar copia", ::put).code
        // Falta la carpeta: es la primera vez, o alguien la ha borrado.
        if ((code == 404 || code == 409) && !a.folder.isNullOrEmpty()) { makeFolders(a); code = insist("guardar copia", ::put).code }
        if (code !in 200..204) throw Failure(folderProblem(code))
        if (download(a)?.contentEquals(sealed) != true) throw Failure(CloudProblem.NOT_FOUND)
        val saved = a.copy(lastHash = hash(sealed), savedAt = backup.savedAt)
        save(saved)
        mutableState.value = connected(saved)
    }

    private fun problemOf(code: Int) = when (code) {
        401, 403 -> CloudProblem.BAD_KEY
        in 300..399, 404, 405, 409 -> CloudProblem.NOT_FOUND
        507 -> CloudProblem.FULL
        else -> CloudProblem.LATER
    }

    private fun hash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun kept(): Kept? = vault.load()?.let { json.decodeFromString(Kept.serializer(), it) }
    private fun keep(k: Kept) = vault.save(json.encodeToString(Kept.serializer(), k))
    private fun pending(): Login? = kept()?.login
    private fun load(): Account? = kept()?.account
    private fun save(a: Account) = keep(Kept(account = a))

    private fun problemOf(e: Exception): CloudProblem {
        // Sin el mensaje, que podría llevar la dirección.
        val short = (e as? Failure)?.problem?.name ?: e.javaClass.simpleName
        Log.w("RPHealth", "Nube: $short")
        note("problema: $short")
        return when (e) {
            is Failure -> e.problem
            is IOException -> CloudProblem.OFFLINE
            is GeneralSecurityException, is SerializationException -> CloudProblem.LOST_KEY
            else -> throw e
        }
    }

    companion object {
        /** Los que se proponen. */
        const val NAME = "rphealth-partida"
        const val FOLDER = "RPHealth"
        const val ENDING = ".rphealth"
        private const val MAX_NAME = 80
        private val RETRIES = listOf(500L, 2_000L)
        private const val EVERY_MILLIS = 30 * 60_000L
        private const val FORM = "application/x-www-form-urlencoded"
        private const val ASK_MILLIS = 2_000L

        /** Lo que Nextcloud guarda la petición. */
        private const val PERMISSION_MILLIS = 20 * 60_000L
        private val INNER_PAGES = setOf("index.php", "apps", "login", "remote.php")
    }
}
