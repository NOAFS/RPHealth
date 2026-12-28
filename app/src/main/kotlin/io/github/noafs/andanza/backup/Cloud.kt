package io.github.noafs.andanza.backup

import android.util.Log
import io.github.noafs.andanza.BuildConfig
import io.github.noafs.andanza.data.Save
import io.github.noafs.andanza.link.Vault
import io.github.noafs.andanza.reading.Answer
import io.github.noafs.andanza.reading.RealWeb
import io.github.noafs.andanza.reading.Web
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import java.security.GeneralSecurityException
import java.util.Base64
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

interface Dav {
    /** Lee (sin [body]) o escribe un archivo de un servidor WebDAV. */
    @Throws(IOException::class)
    fun call(url: String, user: String, password: String, body: String?): Answer

    /** Pide a Nextcloud que olvide [password], que es la que dio al juego. [url] es la de su página para eso. */
    @Throws(IOException::class)
    fun revoke(url: String, user: String, password: String): Answer
}

object RealDav : Dav {
    private const val TIMEOUT = 20_000

    override fun call(url: String, user: String, password: String, body: String?) = open(url, user, password) { http ->
        if (body != null) {
            val bytes = body.encodeToByteArray()
            http.requestMethod = "PUT"
            http.doOutput = true
            http.setFixedLengthStreamingMode(bytes.size)
            http.setRequestProperty("Content-Type", "application/json")
            http.outputStream.use { it.write(bytes) }
        }
        val code = http.responseCode
        Answer(code, if (body == null && code == 200) http.inputStream.use(::readLimited) else "")
    }

    override fun revoke(url: String, user: String, password: String) = open(url, user, password) { http ->
        http.requestMethod = "DELETE"
        http.setRequestProperty("OCS-APIRequest", "true")
        Answer(http.responseCode, "")
    }

    private fun open(url: String, user: String, password: String, use: (HttpURLConnection) -> Answer): Answer {
        val http = URL(url).openConnection() as HttpURLConnection
        try {
            http.connectTimeout = TIMEOUT
            http.readTimeout = TIMEOUT
            http.useCaches = false
            // Una redirección se llevaría la contraseña a otro sitio.
            http.instanceFollowRedirects = false
            http.setRequestProperty("User-Agent", "Andanza/${BuildConfig.VERSION_NAME}")
            http.setRequestProperty("Authorization", "Basic " + Base64.getEncoder().encodeToString("$user:$password".encodeToByteArray()))
            return use(http)
        } finally {
            http.disconnect()
        }
    }
}

/** Lee hasta [Backup.MAX_BYTES]; algo más grande no es una partida. */
fun readLimited(from: InputStream): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val n = from.read(buffer)
        if (n < 0) return out.toByteArray().decodeToString()
        out.write(buffer, 0, n)
        if (out.size() > Backup.MAX_BYTES) throw IOException("Demasiado grande")
    }
}

enum class CloudProblem { OFFLINE, INSECURE, BAD_ADDRESS, BAD_KEY, NOT_FOUND, FULL, TOO_NEW, LATER, LOST_KEY, NOT_NEXTCLOUD, EXPIRED }

sealed interface CloudState {
    data class Off(val problem: CloudProblem? = null) : CloudState
    data object Busy : CloudState

    /** Hay que dar permiso en [page], que es del Nextcloud de la persona. */
    data class Waiting(val page: String) : CloudState

    /** En la nube hay una partida que no subió este teléfono: decide la persona cuál se queda. */
    data class Choosing(val found: Backup) : CloudState

    /** [savedAt] es null mientras no se haya guardado nada. */
    data class Connected(val savedAt: Long?, val problem: CloudProblem? = null) : CloudState
}

/** La copia en Nextcloud o en cualquier WebDAV: un solo archivo, [FILE], en la carpeta de la dirección. */
class Cloud(
    private val vault: Vault,
    private val dav: Dav = RealDav,
    private val web: Web = RealWeb,
    /** Lo que hay que subir, y cómo leer lo que baja. */
    private val current: suspend () -> Save?,
    private val read: (String) -> BackupReading,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    /** [server] solo está si la contraseña la dio Nextcloud al juego: sirve para devolverla. */
    @Serializable
    private data class Account(val base: String, val user: String, val password: String, val lastId: String? = null, val savedAt: Long? = null, val server: String? = null)

    /** Un permiso pedido en el navegador. Se guarda porque Android puede cerrar el juego mientras tanto. */
    @Serializable
    private data class Login(val server: String, val page: String, val poll: String, val token: String, val since: Long)

    /** Lo que hay en [vault]. La cuenta va suelta, como antes de que hubiera permisos. */
    @Serializable
    private data class Pending(val login: Login? = null)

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
    private val mutableState = MutableStateFlow<CloudState>(CloudState.Off())
    val state = mutableState.asStateFlow()

    /** Mira si ya estaba conectada, o a la espera de un permiso. */
    suspend fun open() = locked {
        if (mutableState.value != CloudState.Off()) return@locked
        val login = pending()
        if (login != null) mutableState.value = CloudState.Waiting(login.page)
        else load()?.let { mutableState.value = CloudState.Connected(it.savedAt) }
    }

    /** Pide permiso al Nextcloud de [address]. La persona lo da en el navegador, y [awaitPermission] lo recoge. */
    suspend fun askNextcloud(address: String) = locked {
        mutableState.value = CloudState.Busy
        try {
            val server = serverOf(address)
            val answer = web.post("$server/index.php/login/v2", FORM, "", null)
            if (answer.code == 429 || answer.code >= 500) throw Failure(CloudProblem.LATER)
            if (answer.code != 200) throw Failure(CloudProblem.NOT_NEXTCLOUD)
            val start = parse(Start.serializer(), answer.body)
            val login = Login(server, onServer(server, start.login), onServer(server, start.poll.endpoint), start.poll.token, clock())
            vault.save(json.encodeToString(Pending.serializer(), Pending(login)))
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
                web.post(login.poll, FORM, "token=${URLEncoder.encode(login.token, "UTF-8")}", null)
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
            mutableState.value = CloudState.Busy
            firstCopy(account)
        } catch (e: Exception) {
            vault.clear()
            mutableState.value = CloudState.Off(problemOf(e))
        }
    }

    /** Con el permiso ya dado, un fallo no lo pierde: se volverá a intentar. */
    private suspend fun firstCopy(account: Account) {
        try {
            val found = download(account)
            if (found != null) mutableState.value = CloudState.Choosing(found)
            else if (current()?.game != null) upload(account)
            else {
                giveBack(account)
                vault.clear()
                mutableState.value = CloudState.Off(CloudProblem.NOT_FOUND)
            }
        } catch (e: Exception) {
            mutableState.value = CloudState.Connected(null, problemOf(e))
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
        try { dav.revoke("$server/ocs/v2.php/core/apppassword", account.user, account.password) } catch (_: IOException) { }
    }

    /** Prueba la dirección y, si va, guarda allí la partida. Si ya hay una, pregunta. */
    suspend fun connect(address: String, user: String, password: String) = locked {
        mutableState.value = CloudState.Busy
        try {
            var problem = CloudProblem.NOT_FOUND
            for (base in candidates(address)) {
                val account = Account(base, user.trim(), password.trim())
                try {
                    val found = download(account)
                    if (found != null) {
                        save(account)
                        mutableState.value = CloudState.Choosing(found)
                    } else if (current()?.game != null) upload(account) else throw Failure(CloudProblem.NOT_FOUND)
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
            val account = load() ?: throw Failure(CloudProblem.LOST_KEY)
            val found = download(account)
            // Otro teléfono ha guardado la suya, o aquí se ha empezado otra partida: no se pisa sin preguntar.
            if (found != null && found.id != account.lastId) mutableState.value = CloudState.Choosing(found)
            else if (current()?.game != null) upload(account)
        } catch (e: Exception) {
            mutableState.value = now.copy(problem = problemOf(e))
        }
    }

    /** La persona se queda con la de este teléfono, que sustituye a la de la nube. */
    suspend fun keepMine() = locked {
        val before = mutableState.value as? CloudState.Choosing ?: return@locked
        try {
            upload(load() ?: throw Failure(CloudProblem.LOST_KEY))
        } catch (e: Exception) {
            // Se vuelve a preguntar en el próximo intento, porque la de la nube sigue siendo otra.
            mutableState.value = CloudState.Connected(load()?.savedAt ?: before.found.savedAt, problemOf(e))
        }
    }

    /** La de la nube ya está puesta en este teléfono: desde ahora es también la suya. */
    suspend fun took(found: Backup) = locked {
        val account = load()?.copy(lastId = found.id, savedAt = found.savedAt) ?: return@locked
        save(account)
        mutableState.value = CloudState.Connected(found.savedAt)
    }

    /** Aquí ha cambiado la partida entera. Antes de pisar la de la nube habrá que preguntar. */
    suspend fun forgetCopy() = locked {
        load()?.let { save(it.copy(lastId = null, savedAt = null)) }
        if (mutableState.value is CloudState.Connected) mutableState.value = CloudState.Connected(null)
    }

    /** Olvida la cuenta. Lo guardado en la nube se queda allí. */
    suspend fun disconnect() = locked {
        runCatching { load() }.getOrNull()?.let(::giveBack)
        vault.clear()
        mutableState.value = CloudState.Off()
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
    private fun download(a: Account): Backup? {
        val answer = dav.call("${a.base}/$FILE", a.user, a.password, null)
        return when (answer.code) {
            200 -> when (val r = read(answer.body)) {
                is BackupReading.Ready -> r.backup
                BackupReading.TooNew -> throw Failure(CloudProblem.TOO_NEW)
                BackupReading.Odd -> throw Failure(CloudProblem.NOT_FOUND)
            }
            404 -> null
            else -> throw Failure(problemOf(answer.code))
        }
    }

    /** Guarda y vuelve a leer: hay servidores que contestan que sí a cualquier cosa. */
    private suspend fun upload(a: Account) {
        val backup = Backup.of(current()?.takeIf { it.game != null } ?: return, clock())
        val code = dav.call("${a.base}/$FILE", a.user, a.password, backup.write()).code
        if (code !in 200..204) throw Failure(problemOf(code))
        if (download(a)?.id != backup.id) throw Failure(CloudProblem.NOT_FOUND)
        save(a.copy(lastId = backup.id, savedAt = backup.savedAt))
        mutableState.value = CloudState.Connected(backup.savedAt)
    }

    private fun problemOf(code: Int) = when (code) {
        401, 403 -> CloudProblem.BAD_KEY
        in 300..399, 404, 405, 409 -> CloudProblem.NOT_FOUND
        507 -> CloudProblem.FULL
        else -> CloudProblem.LATER
    }

    private fun pending(): Login? = vault.load()?.let { json.decodeFromString(Pending.serializer(), it).login }
    private fun load(): Account? = if (pending() != null) null else vault.load()?.let { json.decodeFromString(Account.serializer(), it) }
    private fun save(a: Account) = vault.save(json.encodeToString(Account.serializer(), a))

    private fun problemOf(e: Exception): CloudProblem {
        // Sin el mensaje, que podría llevar la dirección.
        Log.w("Andanza", "Nube: ${(e as? Failure)?.problem ?: e.javaClass.simpleName}")
        return when (e) {
            is Failure -> e.problem
            is IOException -> CloudProblem.OFFLINE
            is GeneralSecurityException, is SerializationException -> CloudProblem.LOST_KEY
            else -> throw e
        }
    }

    companion object {
        const val FILE = "andanza-partida.json"
        private const val EVERY_MILLIS = 30 * 60_000L
        private const val FORM = "application/x-www-form-urlencoded"
        private const val ASK_MILLIS = 2_000L

        /** Lo que Nextcloud guarda la petición. */
        private const val PERMISSION_MILLIS = 20 * 60_000L
        private val INNER_PAGES = setOf("index.php", "apps", "login", "remote.php")
    }
}
