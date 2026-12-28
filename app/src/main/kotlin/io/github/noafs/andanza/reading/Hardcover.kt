package io.github.noafs.andanza.reading

import android.util.Log
import io.github.noafs.andanza.BuildConfig
import io.github.noafs.andanza.core.BookRead
import io.github.noafs.andanza.link.Vault
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

class Answer(val code: Int, val body: String)

/** Lo único que habla con internet en todo el juego. */
fun interface Web {
    @Throws(IOException::class)
    fun post(url: String, type: String, body: String, token: String?): Answer
}

object RealWeb : Web {
    private const val TIMEOUT = 15_000

    override fun post(url: String, type: String, body: String, token: String?): Answer {
        val http = URL(url).openConnection() as HttpURLConnection
        try {
            http.requestMethod = "POST"
            http.connectTimeout = TIMEOUT
            http.readTimeout = TIMEOUT
            // Una redirección se llevaría la clave a otro sitio.
            http.instanceFollowRedirects = false
            http.doOutput = true
            http.setRequestProperty("Content-Type", type)
            http.setRequestProperty("Accept", "application/json")
            http.setRequestProperty("User-Agent", "Andanza/${BuildConfig.VERSION_NAME}")
            if (token != null) http.setRequestProperty("Authorization", "Bearer $token")
            http.outputStream.use { it.write(body.encodeToByteArray()) }
            val stream = if (http.responseCode < 400) http.inputStream else http.errorStream
            return Answer(http.responseCode, stream?.use { it.readBytes().decodeToString() }.orEmpty())
        } finally {
            http.disconnect()
        }
    }
}

enum class ReadingProblem { OFFLINE, REFUSED, EXPIRED, BAD_KEY, LATER, ODD }

sealed interface ReadingState {
    data class Off(val problem: ReadingProblem? = null) : ReadingState

    /** Hay que aceptar [code] en [page], que es de Hardcover. */
    data class Waiting(val code: String, val page: String) : ReadingState
    data class Connected(val problem: ReadingProblem? = null) : ReadingState
}

/** El progreso de lectura de Hardcover. Solo lee. No envía nada del juego ni de salud. */
class Hardcover(
    private val vault: Vault,
    private val web: Web = RealWeb,
    private val clientId: String = BuildConfig.HARDCOVER_CLIENT_ID,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    @Serializable
    private data class Keys(val access: String, val refresh: String? = null, val expires: Long = Long.MAX_VALUE)

    private class Failure(val problem: ReadingProblem) : Exception(problem.name)

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var lastRead = 0L
    private val mutableState = MutableStateFlow<ReadingState>(ReadingState.Off())
    val state = mutableState.asStateFlow()

    /** Sin el juego registrado en Hardcover solo se puede entrar con una clave personal. */
    val canSignIn get() = clientId.isNotEmpty()

    /** Mira si ya estaba conectado. */
    suspend fun open() = withContext(Dispatchers.IO) {
        mutex.withLock { if (mutableState.value == ReadingState.Off() && load() != null) mutableState.value = ReadingState.Connected() }
    }

    /** Pide un código y espera a que la persona lo acepte en la web. Devuelve si se ha conectado. */
    suspend fun signIn(): Boolean = withContext(Dispatchers.IO) {
        try {
            val start = form("device", "client_id" to clientId, "scope" to SCOPE)
            if (start.code != 200) throw Failure(ReadingProblem.LATER)
            val device = parse(start.body)
            val code = device.text("user_code")
            val page = (device["verification_uri_complete"] as? JsonPrimitive)?.contentOrNull ?: device.text("verification_uri")
            if (!page.startsWith(SITE)) throw Failure(ReadingProblem.ODD)
            val waiting = ReadingState.Waiting(code, page)
            mutableState.value = waiting
            var wait = (device["interval"] as? JsonPrimitive)?.doubleOrNull?.toLong()?.coerceIn(1, 60) ?: 5
            val end = clock() + ((device["expires_in"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 600) * 1000
            while (clock() < end) {
                pause(wait * 1000)
                if (mutableState.value !== waiting) return@withContext false
                val answer = try {
                    form("token", "client_id" to clientId, "grant_type" to "urn:ietf:params:oauth:grant-type:device_code", "device_code" to device.text("device_code"))
                } catch (_: IOException) {
                    // Al ir al navegador, Android puede cortar la red un momento.
                    continue
                }
                if (answer.code == 200) {
                    mutex.withLock {
                        if (mutableState.value !== waiting) return@withContext false
                        connect(keysFrom(answer.body))
                    }
                    return@withContext true
                }
                when (errorOf(answer)) {
                    "authorization_pending" -> Unit
                    "slow_down" -> wait += 5
                    "access_denied" -> throw Failure(ReadingProblem.REFUSED)
                    "expired_token" -> throw Failure(ReadingProblem.EXPIRED)
                    else -> if (answer.code < 500 && answer.code != 429) throw Failure(ReadingProblem.ODD)
                }
            }
            throw Failure(ReadingProblem.EXPIRED)
        } catch (e: Exception) {
            mutableState.value = ReadingState.Off(problemOf(e))
            false
        }
    }

    /** Entra con una clave creada a mano en la web de Hardcover. */
    suspend fun useKey(key: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val keys = Keys(key.trim().removePrefix("Bearer ").trim())
                if (keys.access.isEmpty() || keys.access.any { it <= ' ' || it > '~' }) throw Failure(ReadingProblem.BAD_KEY)
                val answer = query(keys)
                if (answer.code == 401 || answer.code == 403) throw Failure(ReadingProblem.BAD_KEY)
                booksFrom(answer)
                connect(keys)
                true
            } catch (e: Exception) {
                mutableState.value = ReadingState.Off(problemOf(e))
                false
            }
        }
    }

    private fun connect(keys: Keys) {
        save(keys)
        lastRead = 0
        mutableState.value = ReadingState.Connected()
    }

    fun cancel() {
        if (mutableState.value is ReadingState.Waiting) mutableState.value = ReadingState.Off()
    }

    /** Las últimas lecturas, o null si no toca o no se ha podido. */
    suspend fun read(): List<BookRead>? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (mutableState.value !is ReadingState.Connected || clock() - lastRead in 0 until EVERY_MILLIS) return@withLock null
            try {
                var keys = load() ?: throw Failure(ReadingProblem.EXPIRED)
                if (clock() > keys.expires - MARGIN_MILLIS) keys = renew(keys)
                var answer = query(keys)
                if (answer.code == 401 && keys.refresh != null) answer = query(renew(keys))
                val books = booksFrom(answer)
                lastRead = clock()
                mutableState.value = ReadingState.Connected()
                books
            } catch (e: Exception) {
                mutableState.value = ReadingState.Connected(problemOf(e))
                null
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val keys = runCatching { load() }.getOrNull()
            vault.clear()
            mutableState.value = ReadingState.Off()
            // Se avisa a Hardcover para que la olvide también. Si no hay red, caduca sola.
            if (keys?.refresh != null) try { form("revoke", "client_id" to clientId, "token" to keys.refresh, "token_type_hint" to "refresh_token") } catch (_: IOException) { }
        }
    }

    /** Cada renovación gasta la clave anterior, así que la nueva se guarda antes de usarla. */
    private fun renew(old: Keys): Keys {
        val refresh = old.refresh ?: throw Failure(ReadingProblem.EXPIRED)
        val answer = form("token", "client_id" to clientId, "grant_type" to "refresh_token", "refresh_token" to refresh)
        if (answer.code != 200) throw Failure(if (errorOf(answer) == "invalid_grant") ReadingProblem.EXPIRED else ReadingProblem.LATER)
        return keysFrom(answer.body, refresh).also(::save)
    }

    private fun keysFrom(body: String, refresh: String? = null): Keys {
        val o = parse(body)
        val life = (o["expires_in"] as? JsonPrimitive)?.doubleOrNull
        return Keys(o.text("access_token"), (o["refresh_token"] as? JsonPrimitive)?.contentOrNull ?: refresh, if (life == null) Long.MAX_VALUE else clock() + (life * 1000).toLong())
    }

    private fun load(): Keys? = vault.load()?.let { json.decodeFromString(Keys.serializer(), it) }
    private fun save(keys: Keys) = vault.save(json.encodeToString(Keys.serializer(), keys))

    private fun form(path: String, vararg fields: Pair<String, String>): Answer =
        web.post("$API/oauth2/$path", "application/x-www-form-urlencoded", fields.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }, null)

    private fun query(keys: Keys): Answer = web.post("$API/v1/graphql", "application/json", buildJsonObject { put("query", QUERY) }.toString(), keys.access)

    private fun parse(body: String): JsonObject = json.parseToJsonElement(body) as? JsonObject ?: throw Failure(ReadingProblem.ODD)
    private fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull ?: throw Failure(ReadingProblem.ODD)
    private fun errorOf(a: Answer): String? = try { (parse(a.body)["error"] as? JsonPrimitive)?.contentOrNull } catch (_: Exception) { null }

    private fun booksFrom(answer: Answer): List<BookRead> {
        when (answer.code) {
            200 -> Unit
            401 -> throw Failure(ReadingProblem.EXPIRED)
            403 -> throw Failure(ReadingProblem.REFUSED)
            else -> throw Failure(ReadingProblem.LATER)
        }
        val me = (parse(answer.body)["data"] as? JsonObject)?.get("me") as? JsonArray ?: throw Failure(ReadingProblem.ODD)
        return me.objects().flatMap { (it["user_books"] as? JsonArray).objects() }.flatMap { entry ->
            val book = entry["book"] as? JsonObject ?: return@flatMap emptyList()
            val edition = entry["edition"] as? JsonObject
            val seconds = edition.number("audio_seconds") ?: 0.0
            val pages = (edition.number("pages") ?: book.number("pages"))?.takeIf { it > 0 } ?: (seconds / SECONDS_PER_PAGE)
            (entry["user_book_reads"] as? JsonArray).objects().mapIndexed { i, read ->
                val precise = (read.number("finished_at_precision") ?: 1.0) <= 1
                BookRead(
                    id = read.text("id"), bookId = book.text("id"), title = book.text("title"), pages = pages.toInt(),
                    read = read.number("progress_pages") ?: read.number("progress_seconds")?.let { it / SECONDS_PER_PAGE } ?: 0.0,
                    startedOn = read.date("started_at"), finishedOn = read.date("finished_at")?.takeIf { precise },
                    // La primera es la lectura más reciente de ese libro.
                    isReading = i == 0 && entry.number("status_id") == READING,
                )
            }
        }
    }

    private fun JsonArray?.objects() = this?.filterIsInstance<JsonObject>().orEmpty()
    private fun JsonObject?.number(name: String) = (this?.get(name) as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.date(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull?.take(10)?.takeIf { DATE.matches(it) }

    private fun problemOf(e: Exception): ReadingProblem {
        // Sin el mensaje, que podría llevar algo de la respuesta.
        Log.w("Andanza", "Hardcover: ${(e as? Failure)?.problem ?: e.javaClass.simpleName}")
        return when (e) {
            is Failure -> e.problem
            is IOException -> ReadingProblem.OFFLINE
            is GeneralSecurityException -> ReadingProblem.EXPIRED
            is SerializationException -> ReadingProblem.ODD
            else -> throw e
        }
    }

    companion object {
        const val SITE = "https://hardcover.app/"
        const val KEYS_PAGE = "https://hardcover.app/account/api"
        private const val API = "https://api.hardcover.app"
        private const val SCOPE = "read:me:content read:library"
        private const val EVERY_MILLIS = 15 * 60_000L
        private const val MARGIN_MILLIS = 60_000L

        /** Un audiolibro cuenta como si cada página durase dos minutos. */
        private const val SECONDS_PER_PAGE = 120.0
        private const val READING = 2.0
        private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")

        /** Libros que se están leyendo, terminados o abandonados, por orden de cambio. */
        const val QUERY = "query { me { user_books(where: {status_id: {_in: [2, 3, 5]}}, order_by: {updated_at: desc}, limit: 40) { " +
            "status_id book { id title pages } edition { pages audio_seconds } user_book_reads(order_by: {id: desc}, limit: 3) { " +
            "id progress_pages progress_seconds started_at finished_at finished_at_precision } } } }"
    }
}
