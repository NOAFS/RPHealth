package io.github.noafs.andanza

import com.sun.net.httpserver.HttpServer
import io.github.noafs.andanza.backup.Backup
import io.github.noafs.andanza.backup.BackupReading
import io.github.noafs.andanza.backup.Cloud
import io.github.noafs.andanza.backup.CloudProblem
import io.github.noafs.andanza.backup.CloudState
import io.github.noafs.andanza.backup.Dav
import io.github.noafs.andanza.backup.RealDav
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.data.Save
import io.github.noafs.andanza.reading.Answer
import io.github.noafs.andanza.reading.Web
import java.io.IOException
import java.net.InetSocketAddress
import java.util.Base64
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

val fakeCloud = FakeCloud()
val cloudSecret = MemoryVault()
val fakeNextcloud = FakeNextcloud()

/** La página de permisos de un Nextcloud que está detrás de un proxy: contesta con su nombre interno. */
class FakeNextcloud : Web {
    /** Cuántas veces dice que aún no. */
    var pending = 1
    var offline = false
    val asked = mutableListOf<String>()

    fun reset() { pending = 1; offline = false; asked.clear() }

    override fun post(url: String, type: String, body: String, token: String?): Answer {
        asked += "$url $body".trim()
        if (offline) throw IOException("sin red")
        return when {
            url.endsWith("/index.php/login/v2") -> Answer(200, """{"poll":{"token":"a&b","endpoint":"http://interno/login/v2/poll"},"login":"http://interno/login/v2/flow/xyz?x=1"}""")
            pending-- > 0 -> Answer(404, "[]")
            else -> Answer(200, """{"server":"http://interno","loginName":"ana","appPassword":"secreta"}""")
        }
    }
}

/** Una carpeta de WebDAV en [root]. Fuera de ella contesta como una web cualquiera. */
class FakeCloud : Dav {
    var root = ""
    var file: String? = null
    var offline = false
    var writes = 0
    val revoked = mutableListOf<String>()

    fun reset(at: String) { root = at; file = null; offline = false; writes = 0; revoked.clear() }

    override fun revoke(url: String, user: String, password: String): Answer {
        if (offline) throw IOException("sin red")
        revoked += "$url $user $password"
        return Answer(200, "")
    }

    override fun call(url: String, user: String, password: String, body: String?): Answer {
        if (offline) throw IOException("sin red")
        if (url != root + Cloud.FILE) return if (body == null) Answer(200, "<html>Hola</html>") else Answer(405, "")
        if (password != "secreta") return Answer(401, "")
        if (body == null) return file?.let { Answer(200, it) } ?: Answer(404, "")
        writes++
        file = body
        return Answer(204, "")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class CloudTest {
    private val engine = Engine()
    private val server = FakeCloud()
    private var now = 1_800_000_000_000L

    private inner class Phone(name: String?) {
        var save = Save(game = name?.let { engine.newGame("roble", now, seed = 1, name = it) })
        val vault = MemoryVault()
        val nextcloud = FakeNextcloud()
        var cloud = newCloud()
        fun newCloud(pause: suspend (Long) -> Unit = { now += it }) = Cloud(vault, server, nextcloud, { save }, { Backup.read(it, engine) }, { now }, pause)
        val state get() = cloud.state.value
        suspend fun connect(password: String = "secreta", address: String = "casa.example") = cloud.connect(address, "ana", password)
    }

    private fun stored() = (Backup.read(server.file!!, engine) as BackupReading.Ready).backup.save.game!!.heroName

    @Test
    fun `encuentra los archivos de Nextcloud y guarda cada media hora`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana")
        phone.connect()
        assertEquals(CloudState.Connected(now), phone.state)
        phone.cloud.sync()
        assertEquals("recién guardada no se repite", 1, server.writes)
        now += 31 * 60_000
        phone.cloud.sync()
        assertEquals(2, server.writes)
        assertEquals("Ana", stored())
    }

    @Test
    fun `con Nextcloud basta la direccion y el permiso del navegador`() = runBlocking {
        server.reset("https://casa.example/nube/remote.php/webdav/")
        val phone = Phone("Ana")
        phone.cloud.askNextcloud(" casa.example/nube/index.php/apps/files/?dir=/ ")
        assertEquals("del servidor solo vale el camino", CloudState.Waiting("https://casa.example/login/v2/flow/xyz?x=1"), phone.state)
        // Android cierra el juego mientras la persona está en el navegador.
        phone.cloud = phone.newCloud()
        phone.cloud.open()
        assertTrue(phone.state is CloudState.Waiting)
        phone.nextcloud.offline = true
        launch { delay(20); phone.nextcloud.offline = false }
        phone.cloud = phone.newCloud(pause = { delay(5) }).also { it.open() }
        phone.cloud.awaitPermission()
        assertEquals(CloudState.Connected(now), phone.state)
        assertEquals("Ana", stored())
        assertEquals("https://casa.example/nube/index.php/login/v2", phone.nextcloud.asked.first())
        assertEquals("https://casa.example/login/v2/poll token=a%26b", phone.nextcloud.asked.last())
        phone.cloud = phone.newCloud().also { it.open() }
        assertEquals("sigue conectada otro día", CloudState.Connected(now), phone.state)
        phone.cloud.disconnect()
        assertEquals(listOf("https://casa.example/nube/ocs/v2.php/core/apppassword ana secreta"), server.revoked)
        assertNull(phone.vault.load())
    }

    @Test
    fun `el permiso puede caducar, cancelarse o pedirse donde no hay Nextcloud`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val late = Phone("Ana").also { it.nextcloud.pending = Int.MAX_VALUE }
        late.cloud.askNextcloud("casa.example")
        late.cloud.awaitPermission()
        assertEquals(CloudState.Off(CloudProblem.EXPIRED), late.state)
        assertNull(late.vault.load())

        val cancelled = Phone("Ana")
        cancelled.cloud.askNextcloud("casa.example")
        cancelled.cloud.cancelPermission()
        cancelled.cloud.awaitPermission()
        assertEquals(CloudState.Off(), cancelled.state)
        assertNull(cancelled.vault.load())

        val empty = Phone(null)
        empty.cloud.askNextcloud("casa.example")
        empty.cloud.awaitPermission()
        assertEquals("sin partida ni copia no se queda con el permiso", CloudState.Off(CloudProblem.NOT_FOUND), empty.state)
        assertEquals(1, server.revoked.size)

        for ((address, problem) in listOf("http://casa.example" to CloudProblem.INSECURE, "una casa" to CloudProblem.BAD_ADDRESS)) {
            val other = Phone("Ana").also { it.cloud.askNextcloud(address) }
            assertEquals(address, CloudState.Off(problem), other.state)
        }
        for ((answer, problem) in listOf(Answer(200, "<html>") to CloudProblem.NOT_NEXTCLOUD, Answer(404, "") to CloudProblem.NOT_NEXTCLOUD, Answer(503, "") to CloudProblem.LATER)) {
            val cloud = Cloud(MemoryVault(), server, { _, _, _, _ -> answer }, { null }, { Backup.read(it, engine) })
            cloud.askNextcloud("casa.example")
            assertEquals(CloudState.Off(problem), cloud.state.value)
        }
    }

    @Test
    fun `si falla la primera copia no se pierde el permiso`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana")
        phone.cloud.askNextcloud("casa.example")
        server.offline = true
        phone.cloud.awaitPermission()
        assertEquals(CloudState.Connected(null, CloudProblem.OFFLINE), phone.state)
        server.offline = false
        phone.cloud.sync()
        assertEquals(CloudState.Connected(now), phone.state)
    }

    @Test
    fun `vale cualquier carpeta de WebDAV y las malas direcciones se explican`() = runBlocking {
        server.reset("https://casa.example/dav/juegos/")
        val phone = Phone("Ana")
        phone.connect(address = "https://casa.example/dav/juegos/")
        assertEquals(CloudState.Connected(now), phone.state)
        for ((address, problem) in listOf("http://casa.example" to CloudProblem.INSECURE, "https://ana:x@casa.example" to CloudProblem.BAD_ADDRESS, "una casa" to CloudProblem.BAD_ADDRESS, "otra.example" to CloudProblem.NOT_FOUND)) {
            val other = Phone("Ana")
            other.connect(address = address)
            assertEquals(address, CloudState.Off(problem), other.state)
        }
        val wrong = Phone("Ana")
        wrong.connect("mala", "https://casa.example/dav/juegos")
        assertEquals(CloudState.Off(CloudProblem.BAD_KEY), wrong.state)
    }

    @Test
    fun `no pisa la partida de otro telefono sin preguntar`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val first = Phone("Ana").also { it.connect() }
        val second = Phone("Berta").also { it.connect() }
        assertEquals("Ana", (second.state as CloudState.Choosing).found.save.game!!.heroName)
        assertEquals("Ana", stored())
        second.cloud.keepMine()
        assertEquals("Berta", stored())
        now += 3_600_000
        first.cloud.sync()
        val found = (first.state as CloudState.Choosing).found
        first.save = found.save
        first.cloud.took(found)
        first.cloud.sync(force = true)
        assertTrue(first.state is CloudState.Connected)
        assertEquals("Berta", stored())
    }

    @Test
    fun `empezar de nuevo no borra la copia`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana").also { it.connect() }
        phone.save = Save()
        phone.cloud.forgetCopy()
        phone.cloud.sync()
        assertTrue(phone.state is CloudState.Choosing)
        phone.cloud.keepMine()
        assertEquals("sin partida no se sube nada", "Ana", stored())
        phone.save = Phone("Nueva").save
        phone.cloud.sync(force = true)
        assertEquals("Ana", stored())
    }

    @Test
    fun `sin partida ni copia no hay nada que recuperar, y sin red se espera`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val empty = Phone(null).also { it.connect() }
        assertEquals(CloudState.Off(CloudProblem.NOT_FOUND), empty.state)
        val phone = Phone("Ana").also { it.connect() }
        val saved = now
        server.offline = true
        now += 3_600_000
        phone.cloud.sync()
        assertEquals(CloudState.Connected(saved, CloudProblem.OFFLINE), phone.state)
        server.offline = false
        phone.cloud.sync()
        assertEquals(CloudState.Connected(now), phone.state)
    }

    @Test
    fun `solo acepta partidas que se pueden jugar`() {
        val good = Backup.of(Phone("Ana").save, now)
        assertEquals(good, (Backup.read(good.write(), engine) as BackupReading.Ready).backup)
        assertEquals(BackupReading.TooNew, Backup.read(good.copy(andanza = 2).write(), engine))
        for (bad in listOf("", "{}", "hola", good.write().dropLast(5), Backup.of(Save(), now).write(), good.write().replace(Regex("\"lastDate\":\"[^\"]*\""), "\"lastDate\":\"ayer\""))) {
            assertEquals(bad.take(40), BackupReading.Odd, Backup.read(bad, engine))
        }
    }

    @Test
    fun `habla con un servidor de verdad`() {
        var stored: String? = null
        var last = ""
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/") { x ->
            val allowed = x.requestHeaders.getFirst("Authorization") == "Basic " + Base64.getEncoder().encodeToString("ana:señal".encodeToByteArray())
            last = x.requestMethod
            val body = x.requestBody.readBytes().decodeToString()
            when {
                x.requestURI.path == "/otra" -> { x.responseHeaders.add("Location", "/"); x.sendResponseHeaders(302, -1) }
                !allowed -> x.sendResponseHeaders(401, -1)
                x.requestMethod == "PUT" -> { stored = body; x.sendResponseHeaders(201, -1) }
                stored == null -> x.sendResponseHeaders(404, -1)
                else -> stored!!.encodeToByteArray().let { x.sendResponseHeaders(200, it.size.toLong()); x.responseBody.write(it) }
            }
            x.close()
        }
        http.start()
        try {
            val url = "http://127.0.0.1:${http.address.port}/partida.json"
            assertEquals(404, RealDav.call(url, "ana", "señal", null).code)
            assertEquals(201, RealDav.call(url, "ana", "señal", "{\"ñ\":1}").code)
            assertEquals("{\"ñ\":1}", RealDav.call(url, "ana", "señal", null).body)
            assertEquals(401, RealDav.call(url, "ana", "otra", null).code)
            assertEquals("DELETE", http.let { RealDav.revoke(url, "ana", "señal"); last })
            assertEquals("no sigue redirecciones con la contraseña", 302, RealDav.call(url.replace("partida.json", "otra"), "ana", "señal", null).code)
        } finally {
            http.stop(0)
        }
    }
}
