package io.github.noafs.rphealth.link

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import io.github.noafs.rphealth.core.DayTasks
import io.github.noafs.rphealth.core.Urdimbre
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Lo que la persona puede arreglar, y [LATER] para lo que se arregla solo. */
enum class LinkProblem { NOT_INSTALLED, CLOSED, NOT_WAITING, BUSY, FORGOTTEN, ANOTHER_APP, UNREADABLE, CANNOT_SAVE, LATER }

sealed interface LinkState {
    data class Off(val problem: LinkProblem? = null) : LinkState
    data class Comparing(val code: String, val acceptedHere: Boolean) : LinkState
    data class Connected(val problem: LinkProblem? = null) : LinkState
}

sealed interface Reading {
    data class Days(val days: List<DayTasks>) : Reading

    /** No llegarán tareas hasta que la persona haga algo. */
    data object Gone : Reading
    data object Later : Reading
}

/** Huellas de los certificados de una app: la última es la actual y las anteriores, las que renovó. */
fun certificatesOf(packages: PackageManager, name: String): List<String> = try {
    packages.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.takeIf { !it.hasMultipleSigners() }
        ?.signingCertificateHistory.orEmpty().map { Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }
} catch (_: PackageManager.NameNotFoundException) {
    emptyList()
}

/** La conexión con Urdimbre en el mismo teléfono. El contrato es docs/game.md de NOAFS/gtd-app. */
class UrdimbreLink(private val context: Context, private val vault: Vault) {
    @Serializable
    private data class Paired(val certificate: String, val toGame: String, val toUrdimbre: String)

    private class Pairing(val certificate: String, val keys: LinkKeys, val code: String)

    private class LinkError(val code: String) : Exception(code)

    private val lock = Any()
    private var paired: Paired? = null
    private var pairing: Pairing? = null
    private var loaded = false
    private val asking = AtomicBoolean()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mutableState = MutableStateFlow<LinkState>(LinkState.Off())
    val state = mutableState.asStateFlow()

    /** Lee la conexión guardada. Si Keystore no contesta se conserva y se vuelve a probar en la próxima llamada. */
    private fun load(): Paired? = synchronized(lock) {
        if (loaded) return paired
        try {
            paired = vault.load()?.let { Json.decodeFromString(Paired.serializer(), it) }
            loaded = true
            if (paired != null) mutableState.value = LinkState.Connected()
        } catch (e: Exception) {
            Log.w(TAG, "No se puede leer la conexión: ${e.javaClass.simpleName}")
            mutableState.value = LinkState.Connected(LinkProblem.UNREADABLE)
        }
        paired
    }

    /** Si hay una conexión guardada, aunque ahora no se pueda leer. */
    suspend fun isConnected(): Boolean = withContext(Dispatchers.IO) { load(); mutableState.value is LinkState.Connected }

    // ---------- Emparejar ----------

    /** Pide conectar. Deja el código en [state], o el problema. */
    suspend fun pair() = withContext(Dispatchers.IO) {
        if (load() != null || mutableState.value is LinkState.Connected) return@withContext
        try {
            val certificate = certificatesOf(context.packageManager, PACKAGE).lastOrNull() ?: throw LinkError(NOT_INSTALLED)
            val handshake = LinkCrypto.Handshake()
            val start = call("pair_start", certificate) { putByteArray("commitment", handshake.commitment) }
            val finish = handshake.finish(start.bytes("key"), start.bytes("nonce"))
            call("pair_finish", certificate) { putByteArray("key", handshake.key); putByteArray("nonce", handshake.nonce) }
            synchronized(lock) {
                pairing = Pairing(certificate, finish.first, finish.second)
                mutableState.value = LinkState.Comparing(finish.second, acceptedHere = false)
            }
        } catch (e: Exception) {
            stopPairing(problemOf(e))
        }
    }

    /** La persona ha visto [code] también en Urdimbre. */
    fun accept(code: String) = synchronized(lock) {
        if (pairing?.code == code) mutableState.value = LinkState.Comparing(code, acceptedHere = true)
    }

    fun cancelPairing() = stopPairing(null)

    /** Mira si Urdimbre ha aceptado. Devuelve true cuando las dos partes han dicho que sí y queda conectado. */
    suspend fun checkPairing(): Boolean = withContext(Dispatchers.IO) {
        val current = synchronized(lock) { pairing } ?: return@withContext false
        try {
            val accepted = call("pair_status", current.certificate).getString("state") == "accepted"
            synchronized(lock) {
                val here = (mutableState.value as? LinkState.Comparing)?.acceptedHere == true
                if (!accepted || !here || pairing !== current) return@withContext false
                val done = Paired(current.certificate, encode(current.keys.toGame), encode(current.keys.toUrdimbre))
                try {
                    vault.save(Json.encodeToString(Paired.serializer(), done))
                } catch (e: Exception) {
                    Log.w(TAG, "No se puede guardar la conexión: ${e.javaClass.simpleName}")
                    stopPairing(LinkProblem.CANNOT_SAVE)
                    return@withContext false
                }
                paired = done
                pairing = null
                loaded = true
                mutableState.value = LinkState.Connected()
                true
            }
        } catch (e: Exception) {
            val problem = problemOf(e)
            // Un fallo pasajero no estropea el emparejamiento.
            if (problem != LinkProblem.LATER) synchronized(lock) { if (pairing === current) stopPairing(problem) }
            false
        }
    }

    private fun stopPairing(problem: LinkProblem?) = synchronized(lock) {
        pairing = null
        if (paired == null) mutableState.value = LinkState.Off(problem)
    }

    fun disconnect() = forget(null)

    private fun forget(problem: LinkProblem?) = synchronized(lock) {
        runCatching { vault.clear() }.onFailure { Log.w(TAG, "No se puede borrar la conexión: ${it.javaClass.simpleName}") }
        paired = null
        pairing = null
        loaded = true
        mutableState.value = LinkState.Off(problem)
    }

    // ---------- Lo que lee el juego ----------

    /** Los últimos 30 días. Si Urdimbre no contesta a tiempo se deja para otra vez, sin retener al juego. */
    suspend fun readDays(): Reading {
        if (!asking.compareAndSet(false, true)) return Reading.Later
        val answer = background.async { try { ask() } finally { asking.set(false) } }
        return withTimeoutOrNull(TIME_TO_ANSWER) { answer.await() } ?: Reading.Later
    }

    private fun ask(): Reading {
        val link = load() ?: return if (mutableState.value is LinkState.Connected) Reading.Later else Reading.Gone
        val problem = try {
            val request = LinkCrypto.nonce()
            val answer = call("days", link.certificate) { putByteArray("request", request) }
            val days = Urdimbre.readDays(LinkCrypto.open(decode(link.toGame), "days", request, answer.bytes("data")))
            show(link, null)
            return Reading.Days(days)
        } catch (e: Exception) {
            problemOf(e)
        }
        if (problem == LinkProblem.FORGOTTEN) {
            synchronized(lock) { if (paired === link) forget(problem) }
            return Reading.Gone
        }
        show(link, problem)
        return if (problem == LinkProblem.LATER) Reading.Later else Reading.Gone
    }

    private fun show(link: Paired, problem: LinkProblem?) = synchronized(lock) { if (paired === link) mutableState.value = LinkState.Connected(problem) }

    /** Comprueba quién contesta antes de preguntar. No se puede llamar desde el hilo principal. */
    private fun call(method: String, certificate: String, extras: Bundle.() -> Unit = {}): Bundle {
        val packages = context.packageManager
        val certificates = certificatesOf(packages, PACKAGE)
        if (certificates.isEmpty()) throw LinkError(NOT_INSTALLED)
        if (certificate !in certificates) throw LinkError(ANOTHER_APP)
        // Cualquier app puede quedarse con una dirección que no tiene nadie.
        if (packages.resolveContentProvider(AUTHORITY, 0)?.packageName != PACKAGE) throw LinkError(CLOSED)
        // Con el cliente normal, Android cerraría el juego si Urdimbre se cierra mientras contesta.
        val client = context.contentResolver.acquireUnstableContentProviderClient(Uri.parse("content://$AUTHORITY")) ?: throw LinkError(CLOSED)
        val answer = client.use { it.call(method, null, Bundle().apply { putInt("version", VERSION); extras() }) } ?: throw LinkError("failed")
        answer.getString("error")?.let { throw LinkError(it) }
        return answer
    }

    private fun Bundle.bytes(name: String) = getByteArray(name) ?: throw LinkError("failed")

    private fun problemOf(e: Exception): LinkProblem {
        val code = (e as? LinkError)?.code
        // Sin el mensaje, que podría llevar algo de los datos.
        Log.w(TAG, "Urdimbre no ha contestado bien: ${code ?: e.javaClass.simpleName}")
        return when (code) {
            NOT_INSTALLED -> LinkProblem.NOT_INSTALLED
            ANOTHER_APP -> LinkProblem.ANOTHER_APP
            CLOSED -> LinkProblem.CLOSED
            "not_pairing" -> LinkProblem.NOT_WAITING
            "busy" -> LinkProblem.BUSY
            "not_paired" -> LinkProblem.FORGOTTEN
            else -> LinkProblem.LATER
        }
    }

    // ---------- Lo que lee Urdimbre ----------

    /** Contesta a [StateProvider]. [caller] es quien dice Android que llama, ya comprobado que está solo en su uid. */
    fun answer(caller: String?, method: String, request: ByteArray?, text: () -> String?): Bundle {
        val link = load()
        if (link == null) return error(if (mutableState.value is LinkState.Connected && caller == PACKAGE) "not_ready" else "not_paired")
        if (caller != PACKAGE || link.certificate !in certificatesOf(context.packageManager, PACKAGE)) return error("not_paired")
        if (method != "state" || request?.size != LinkCrypto.NONCE_BYTES) return error("bad_request")
        val message = text() ?: return error("not_ready")
        return Bundle().apply {
            putInt("version", VERSION)
            putByteArray("data", LinkCrypto.seal(decode(link.toUrdimbre), "state", request, message))
        }
    }

    companion object {
        const val PACKAGE = "io.github.noafs.urdimbre"
        const val AUTHORITY = "$PACKAGE.game"
        const val VERSION = 1
        private const val TAG = "RPHealth"
        private const val TIME_TO_ANSWER = 12_000L
        private const val NOT_INSTALLED = "no instalada"
        private const val ANOTHER_APP = "otra firma"
        private const val CLOSED = "sin puerta"

        fun error(code: String) = Bundle().apply { putInt("version", VERSION); putString("error", code) }
        private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
        private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
    }
}
