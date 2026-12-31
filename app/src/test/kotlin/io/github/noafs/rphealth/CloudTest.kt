package io.github.noafs.rphealth

import com.sun.net.httpserver.HttpServer
import io.github.noafs.rphealth.backup.Backup
import io.github.noafs.rphealth.backup.BackupReading
import io.github.noafs.rphealth.backup.Browsing
import io.github.noafs.rphealth.backup.Cloud
import io.github.noafs.rphealth.backup.CloudProblem
import io.github.noafs.rphealth.backup.CloudState
import io.github.noafs.rphealth.backup.CopyDays
import io.github.noafs.rphealth.backup.Dav
import io.github.noafs.rphealth.backup.DavAnswer
import io.github.noafs.rphealth.backup.FolderList
import io.github.noafs.rphealth.backup.RealDav
import io.github.noafs.rphealth.backup.Sealer
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.data.Save
import io.github.noafs.rphealth.reading.Answer
import io.github.noafs.rphealth.reading.Web
import java.io.IOException
import java.net.InetSocketAddress
import java.util.Base64
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** El día en que empiezan las pruebas. */
private val DAY: LocalDate = Instant.ofEpochMilli(1_800_000_000_000L).atZone(ZoneId.systemDefault()).toLocalDate()
private fun file(day: LocalDate = DAY, name: String = Cloud.NAME) = "$name-$day${Cloud.ENDING}"

val fakeCloud = FakeCloud()
val cloudSecret = MemoryVault()
val fakeNextcloud = FakeNextcloud()

/** La página de permisos de un Nextcloud que está detrás de un proxy: contesta con su nombre interno. */
class FakeNextcloud : Web {
    /** Cuántas veces dice que aún no. */
    var pending = 1
    var offline = false
    var hiccups = 0
    val asked = mutableListOf<String>()

    fun reset() { pending = 1; offline = false; hiccups = 0; asked.clear() }

    override fun post(url: String, type: String, body: String, token: String?): Answer {
        asked += "$url $body".trim()
        if (offline || hiccups-- > 0) throw IOException("sin red")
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
    val files = mutableMapOf<String, ByteArray>()
    val folders = mutableSetOf<String>()
    val file get() = files.values.singleOrNull()
    var offline = false

    /** Cuántas llamadas fallan antes de volver a contestar. */
    var hiccups = 0

    /** Dice que guarda y no guarda. */
    var isDeaf = false
    var writes = 0
    val revoked = mutableListOf<String>()

    fun reset(at: String) { root = at; files.clear(); folders.clear(); offline = false; hiccups = 0; writes = 0; revoked.clear() }

    /** Como Nextcloud: solo el camino, y la carpeta misma la primera. */
    private fun inside(url: String): String {
        fun entry(at: String, isFolder: Boolean) = "<d:response><d:href>${java.net.URI(at).rawPath}</d:href><d:propstat><d:prop><d:resourcetype>${if (isFolder) "<d:collection/>" else ""}</d:resourcetype></d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>"
        fun isHere(at: String) = at.substringBeforeLast('/') + "/" == url
        return """<?xml version="1.0"?><d:multistatus xmlns:d="DAV:">${entry(url, true)}${folders.filter(::isHere).joinToString("") { entry("$it/", true) }}${files.keys.filter(::isHere).joinToString("") { entry(it, false) }}</d:multistatus>"""
    }

    private fun fail() { if (offline || hiccups-- > 0) throw IOException("sin red") }
    private fun hasFolderOf(url: String) = url.substringBeforeLast('/').let { it + "/" == root || it in folders }

    override fun send(method: String, url: String, user: String, password: String, destination: String?): DavAnswer {
        fail()
        if (method == "PROPFIND") {
            if (!url.startsWith(root)) return DavAnswer(200, "<html>Hola</html>".encodeToByteArray())
            if (password != "secreta") return DavAnswer(401)
            return if (url == root || url.trimEnd('/') in folders) DavAnswer(207, inside(url).encodeToByteArray()) else DavAnswer(404)
        }
        return DavAnswer(when (method) {
            "DELETE" -> if ("/ocs/" in url) { revoked += "$url $user $password"; 200 } else if (files.remove(url) != null) 204 else 404
            "MKCOL" -> url.trimEnd('/').let { if (!it.startsWith(root)) 403 else if (!hasFolderOf(it)) 409 else if (folders.add(it)) 201 else 405 }
            else -> when {
                url !in files -> 404
                destination!! in files -> 412
                !hasFolderOf(destination) -> 409
                else -> { files[destination] = files.remove(url)!!; 201 }
            }
        })
    }

    override fun call(url: String, user: String, password: String, body: ByteArray?): DavAnswer {
        fail()
        if (!url.startsWith(root)) return if (body == null) DavAnswer(200, "<html>Hola</html>".encodeToByteArray()) else DavAnswer(405)
        if (password != "secreta") return DavAnswer(401)
        if (body == null) return files[url]?.let { DavAnswer(200, it) } ?: DavAnswer(404)
        if (!hasFolderOf(url)) return DavAnswer(409)
        writes++
        if (!isDeaf) files[url] = body
        return DavAnswer(204)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class CloudTest {
    private val engine = Engine()
    private val server = FakeCloud()
    private var now = 1_800_000_000_000L

    /** Barato, para que las pruebas no esperen. */
    private val sealer = Sealer(workFactor = 4)

    /** Su contraseña de las copias lleva su nombre. */
    private inner class Phone(private val name: String?) {
        var save = Save(game = name?.let { engine.newGame("egida", now, seed = 1, name = it) })
        val vault = MemoryVault()
        val nextcloud = FakeNextcloud()
        var cloud = newCloud()
        fun newCloud(pause: suspend (Long) -> Unit = { now += it }) = Cloud(vault, server, nextcloud, { save }, { Backup.read(it, engine) }, sealer, { now }, pause)
        val state get() = cloud.state.value
        val secret = "clave de $name"
        suspend fun connect(password: String = "secreta", address: String = "casa.example") { cloud.connect(address, "ana", password); put() }

        /** Elige carpeta y nombre, y la contraseña si hace falta. */
        suspend fun put(folder: String = "", name: String = Cloud.NAME) { if (state is CloudState.Placing) cloud.place(folder, name); choosePassword() }

        /** Conecta con Nextcloud y acaba con la copia hecha, si no hay otra. */
        suspend fun allow() { cloud.awaitPermission(); put("RPHealth") }
        suspend fun choosePassword() { if (state == CloudState.NeedsPassword) cloud.setPassword(secret) }
        fun found() = (state as CloudState.Choosing).found.save.game!!.heroName
    }

    private fun stored(secret: String, at: String? = null) = sealer.open(secret, if (at == null) server.file!! else server.files.getValue(at))?.let { (Backup.read(it.text, engine) as BackupReading.Ready).backup.save.game!!.heroName }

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
        assertEquals("Ana", stored(phone.secret))
        assertNull(stored("otra contraseña"))
        assertTrue("en el teléfono no queda", phone.secret !in phone.vault.load()!!)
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
        assertEquals(CloudState.Placing(), phone.state)
        // Android cierra el juego antes de que elija la carpeta.
        phone.cloud = phone.newCloud().also { it.open(); it.sync() }
        assertEquals(CloudState.Placing(), phone.state)
        phone.cloud.place("RPHealth", Cloud.NAME)
        assertEquals("nada sale sin contraseña", CloudState.NeedsPassword to 0, phone.state to server.writes)
        // Android cierra el juego antes de que la elija.
        phone.cloud = phone.newCloud().also { it.open(); it.sync() }
        assertEquals(CloudState.NeedsPassword, phone.state)
        phone.choosePassword()
        assertEquals(CloudState.Connected(now, folder = "RPHealth"), phone.state)
        assertEquals("Ana", stored(phone.secret))
        assertEquals("https://casa.example/nube/index.php/login/v2", phone.nextcloud.asked.first())
        assertEquals("https://casa.example/login/v2/poll token=a%26b", phone.nextcloud.asked.last())
        phone.cloud = phone.newCloud().also { it.open() }
        assertEquals("sigue conectada otro día", CloudState.Connected(now, folder = "RPHealth"), phone.state)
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
        empty.cloud.place("", "otra")
        assertEquals("sin partida, solo vale donde haya una copia", CloudState.Placing(CloudProblem.NOT_FOUND), empty.state)
        empty.cloud.disconnect()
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
        phone.allow()
        assertEquals(CloudState.Connected(null, CloudProblem.OFFLINE, "RPHealth"), phone.state)
        server.offline = false
        phone.cloud.sync()
        server.offline = true
        phone.choosePassword()
        assertEquals(CloudState.Connected(null, CloudProblem.OFFLINE, "RPHealth"), phone.state)
        server.offline = false
        phone.cloud.sync()
        assertEquals(CloudState.Connected(now, folder = "RPHealth"), phone.state)
    }

    @Test
    fun `un tropiezo de la red no estropea la conexion, y al fallar del todo se apunta sin direcciones`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana")
        phone.nextcloud.hiccups = 2
        phone.cloud.askNextcloud("casa.example")
        assertTrue(phone.state is CloudState.Waiting)
        server.hiccups = 1
        phone.allow()
        assertEquals(CloudState.Connected(stamp(phone), folder = "RPHealth"), phone.state)

        val notes = mutableListOf<String>()
        val lost = Cloud(MemoryVault(), server, { _, _, _, _ -> throw IOException("Failed to connect to casa.example/192.168.1.20:443", java.net.ConnectException("fe80::1:2:3:4 no contesta")) }, { null }, { Backup.read(it, engine) }, pause = {}, note = { notes += it })
        lost.askNextcloud("casa.example")
        assertEquals(CloudState.Off(CloudProblem.OFFLINE), lost.state.value)
        assertEquals("tres intentos y el resultado", 4, notes.size)
        assertTrue(notes[0], "ConnectException" in notes[0])
        assertTrue(notes[0], notes.none { "casa" in it || "192" in it || "fe80" in it })
    }

    private fun stamp(phone: Phone) = (phone.state as CloudState.Connected).savedAt

    @Test
    fun `la copia cambia de carpeta sin dejar nada en la de antes`() = runBlocking {
        val root = "https://casa.example/remote.php/webdav/"
        server.reset(root)
        val phone = Phone("Ana").also { it.connect() }
        assertEquals("con otro WebDAV va donde diga la dirección", setOf(root + file()), server.files.keys)
        val saved = stamp(phone)
        phone.cloud.browse("")
        phone.cloud.createFolder(" Mis juegos ")
        phone.cloud.createFolder("Año 1")
        phone.cloud.moveTo(phone.cloud.browsing.value.folder, "Ana + yo")
        assertEquals(CloudState.Connected(saved, folder = "Mis juegos/Año 1", name = "Ana + yo"), phone.state)
        assertEquals(setOf(root + "Mis%20juegos/A%C3%B1o%201/Ana%20%2B%20yo-$DAY${Cloud.ENDING}"), server.files.keys)
        now += 3_600_000
        phone.cloud.sync()
        assertEquals("sigue siendo la suya", CloudState.Connected(now, folder = "Mis juegos/Año 1", name = "Ana + yo"), phone.state)
        for (bad in listOf("../fuera", " ", "..")) {
            phone.cloud.moveTo("", bad)
            assertEquals(bad, CloudState.Connected(now, CloudProblem.BAD_FOLDER, "Mis juegos/Año 1", "Ana + yo"), phone.state)
        }
        phone.cloud.browse("Mis juegos")
        assertEquals(Browsing("Mis juegos", FolderList(listOf("Año 1"), emptyList())), phone.cloud.browsing.value)
        phone.cloud.browse("Mis juegos/Año 1")
        assertEquals(FolderList(emptyList(), listOf("Ana + yo-$DAY")), phone.cloud.browsing.value.list)
        phone.cloud.createFolder("a/b")
        assertEquals(Browsing("Mis juegos/Año 1", FolderList(emptyList(), listOf("Ana + yo-$DAY")), CloudProblem.BAD_FOLDER), phone.cloud.browsing.value)
        phone.cloud.browse("No está")
        assertEquals(Browsing("No está", problem = CloudProblem.NOT_FOUND), phone.cloud.browsing.value)
        phone.cloud.moveTo("", Cloud.NAME)
        assertEquals(setOf(root + file()), server.files.keys)

        // Otro teléfono ya guarda en la carpeta nueva: se pregunta y no se pisa ninguna.
        val other = Phone("Berta")
        other.cloud.askNextcloud("casa.example")
        other.allow()
        phone.cloud.moveTo("RPHealth", Cloud.NAME)
        phone.cloud.unlock(other.secret)
        assertEquals("Berta", phone.found())
        assertEquals(2, server.files.size)

        // Alguien borra la carpeta desde fuera.
        server.files.clear(); server.folders.clear()
        other.cloud.sync(force = true)
        assertEquals(setOf(root + "RPHealth/" + file()), server.files.keys)
    }

    private val day = 24 * 3_600_000L
    private fun days(vararg n: Long) = n.map { server.root + file(DAY.plusDays(it)) }.toSet()

    @Test
    fun `RPHealth Debug no ve ni toca las copias de la partida de verdad`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        // Los nombres con los que las guarda RPHealth, en la misma carpeta y con el mismo nombre.
        val real = ((0L..6L).map { server.root + "partida-${DAY.minusDays(it)}.rphealth" } + (server.root + "rphealth-partida.rphealth")).toSet()
        real.forEach { server.files[it] = byteArrayOf(7) }
        val phone = Phone("Ana")
        phone.connect()
        assertEquals("no pregunta cuál se queda", now, (phone.state as CloudState.Connected).savedAt)
        for (n in 1L..9L) { now += day; phone.cloud.sync() }
        phone.cloud.moveTo("Otra", Cloud.NAME)
        phone.cloud.moveTo("", Cloud.NAME)
        assertEquals(7, server.files.keys.count { it.endsWith(".rphealth-debug") })
        assertEquals(real, server.files.filterValues { it.contentEquals(byteArrayOf(7)) }.keys)
        phone.cloud.browse("")
        assertEquals("tampoco las enseña", 7, phone.cloud.browsing.value.list!!.files.size)
    }

    @Test
    fun `una copia por dia, y se quedan las siete ultimas`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        // Se parecen, pero no son suyas.
        val others = listOf("partida-vieja${Cloud.ENDING}", "partida-2020-01-01.txt", "partida-2020-13-01${Cloud.ENDING}", "otra-2020-01-01${Cloud.ENDING}").map { server.root + it }
        others.forEach { server.files[it] = byteArrayOf(1) }
        val phone = Phone("Ana")
        phone.connect()
        now += 3_600_000
        phone.cloud.sync()
        assertEquals("hoy se sustituye", days(0), server.files.keys - others.toSet())
        // Falta algún día: cuentan los días con copia.
        for (n in listOf(1L, 2, 3, 6, 7, 8)) { now = 1_800_000_000_000L + n * day; phone.cloud.sync() }
        assertEquals(days(0, 1, 2, 3, 6, 7, 8), server.files.keys - others.toSet())
        now += day
        server.isDeaf = true
        phone.cloud.sync()
        assertEquals("si la nueva no llega bien, no se borra ninguna", days(0, 1, 2, 3, 6, 7, 8), server.files.keys - others.toSet())
        server.isDeaf = false
        phone.cloud.sync()
        assertEquals(days(1, 2, 3, 6, 7, 8, 9), server.files.keys - others.toSet())
        assertEquals(4, server.files.keys.count { it in others })
        phone.cloud.createFolder("Otra")
        phone.cloud.moveTo("Otra", "mía")
        assertEquals("se mudan todas", 7, server.files.keys.count { "Otra/m%C3%ADa-2027-" in it })
        assertEquals(4 + 7, server.files.size)
    }

    @Test
    fun `se puede volver a la copia de otro dia`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana").also { it.connect() }
        val first = phone.save
        now += day
        phone.save = Phone("Ana dos").save
        phone.cloud.sync()
        val before = phone.state
        phone.cloud.lookBack()
        val all = listOf(DAY, DAY.plusDays(1))
        assertEquals(CloudState.Locked(copies = CopyDays(all, canLeave = true)), phone.state)
        phone.cloud.leave()
        assertEquals(before, phone.state)
        phone.cloud.lookBack()
        phone.cloud.unlock(phone.secret)
        assertEquals("Ana dos", phone.found())
        phone.cloud.pick(DAY)
        phone.cloud.unlock(phone.secret)
        assertEquals("Ana", phone.found())
        phone.save = first
        phone.cloud.took((phone.state as CloudState.Choosing).found)
        phone.cloud.sync()
        assertEquals("no pregunta por la suya de hoy, la sustituye", CloudState.Connected(now), phone.state)
        assertEquals(days(0, 1), server.files.keys)
        assertEquals("Ana", stored(phone.secret, server.root + file(DAY.plusDays(1))))

        // Otro teléfono, sin partida, elige también el día. Y al de antes se le pregunta si aparece una más reciente.
        val other = Phone(null).also { it.connect() }
        other.cloud.pick(DAY)
        other.cloud.unlock(phone.secret)
        other.save = Phone("Berta").save
        other.cloud.took((other.state as CloudState.Choosing).found)
        now += day
        other.cloud.sync()
        assertTrue(other.state is CloudState.Connected)
        phone.cloud.sync(force = true)
        assertEquals(CloudState.Locked(copies = CopyDays(all + DAY.plusDays(2))), phone.state)
    }

    @Test
    fun `la copia unica de antes pasa a llevar su fecha`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val old = server.root + "rphealth-partida${Cloud.ENDING}"
        fun loosen() { server.files[old] = server.files.remove(server.root + file())!! }
        val phone = Phone("Ana").also { it.connect() }
        loosen()
        now += day
        phone.cloud.sync()
        assertEquals(CloudState.Connected(now), phone.state)
        assertEquals(days(0, 1), server.files.keys)

        // Desde un teléfono nuevo, igual, también si no se puede abrir.
        server.files.remove(server.root + file(DAY.plusDays(1)))
        loosen()
        val opens = Phone("Berta").also { it.connect() }
        opens.cloud.unlock(phone.secret)
        opens.cloud.keepMine()
        assertEquals(days(0, 1), server.files.keys)
        server.files.remove(server.root + file(DAY.plusDays(1)))
        loosen()
        val lost = Phone("Carla").also { it.connect() }
        lost.cloud.keepMine()
        lost.choosePassword()
        assertEquals(days(1), server.files.keys)
        assertEquals("Carla", stored(lost.secret))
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
        assertEquals(CloudState.Locked(copies = CopyDays(listOf(DAY))), second.state)
        second.cloud.unlock("no es esta")
        assertEquals(CloudState.Locked(wrong = true, copies = CopyDays(listOf(DAY))), second.state)
        second.cloud.unlock(first.secret)
        assertEquals("Ana", second.found())
        assertEquals("Ana", stored(first.secret))
        second.cloud.keepMine()
        assertEquals("sigue la contraseña que ya sabe", "Berta", stored(first.secret))
        now += 3_600_000
        first.cloud.sync()
        first.cloud.unlock(first.secret)
        val found = (first.state as CloudState.Choosing).found
        first.save = found.save
        first.cloud.took(found)
        first.cloud.sync(force = true)
        assertTrue(first.state is CloudState.Connected)
        assertEquals("Berta", stored(first.secret))
    }

    @Test
    fun `quien ha perdido la contrasena puede sustituir la copia con otra`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val first = Phone("Ana").also { it.connect() }
        val second = Phone("Berta").also { it.connect() }
        second.cloud.keepMine()
        assertEquals("aún no se ha pisado", CloudState.NeedsPassword to "Ana", second.state to stored(first.secret))
        second.choosePassword()
        assertEquals("Berta", stored(second.secret))
        assertNull(stored(first.secret))

        second.cloud.setPassword("una contraseña nueva")
        assertEquals(CloudState.Connected(now), second.state)
        assertEquals("Berta", stored("una contraseña nueva"))
        assertNull(stored(second.secret))
    }

    @Test
    fun `empezar de nuevo no borra la copia`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val phone = Phone("Ana").also { it.connect() }
        phone.save = Save()
        phone.cloud.forgetCopy()
        phone.cloud.sync()
        assertEquals(CloudState.Locked(copies = CopyDays(listOf(DAY))), phone.state)
        phone.cloud.keepMine()
        assertEquals("sin partida no se sube nada", "Ana", stored(phone.secret))
        phone.save = Phone("Nueva").save
        phone.cloud.sync(force = true)
        assertEquals("Ana", stored(phone.secret))
    }

    @Test
    fun `sin partida ni copia no hay nada que recuperar, y sin red se espera`() = runBlocking {
        server.reset("https://casa.example/remote.php/webdav/")
        val empty = Phone(null).also { it.connect() }
        assertEquals(CloudState.Placing(CloudProblem.NOT_FOUND), empty.state)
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
        assertEquals(BackupReading.TooNew, Backup.read(good.copy(format = 2).write(), engine))
        for (bad in listOf("", "{}", "hola", good.write().dropLast(5), good.copy(save = Save(good.save.game!!.copy(version = 5))).write(), Backup.of(Save(), now).write(), good.write().replace(Regex("\"lastDate\":\"[^\"]*\""), "\"lastDate\":\"ayer\""))) {
            assertEquals(bad.take(40), BackupReading.Odd, Backup.read(bad, engine))
        }
    }

    @Test
    fun `entiende las listas de carpetas de otros servidores`() {
        fun entry(href: String, isFolder: Boolean) = "<D:response><D:href>$href</D:href><D:propstat><D:prop><D:resourcetype>${if (isFolder) "<D:collection/>" else ""}</D:resourcetype></D:prop></D:propstat></D:response>"
        fun read(vararg entries: String) = FolderList.read("<D:multistatus xmlns:D='DAV:'>${entries.joinToString("")}</D:multistatus>".encodeToByteArray())
        assertEquals(
            FolderList(listOf("a+b", "Árbol", "Zorro & liebre"), listOf("mía")),
            read(entry("https://casa.example/dav/Zorro%20%26%20liebre", true), entry("https://casa.example/dav/", true), entry("https://casa.example/dav/%C3%81rbol/", true), entry("https://casa.example/dav/a+b/", true), entry("https://casa.example/dav/.oculta/", true), entry("https://casa.example/dav/foto.jpg", false), entry("https://casa.example/dav/m%C3%ADa${Cloud.ENDING}", false)),
        )
        assertEquals(FolderList(emptyList(), emptyList()), read(entry("/", true)))
        for (bad in listOf("", "hola", "<html><body>Hola</body></html>", "<multistatus/>")) assertNull(bad, FolderList.read(bad.encodeToByteArray()))
    }

    @Test
    fun `habla con un servidor de verdad`() {
        var stored: ByteArray? = null
        var last = ""
        val http = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        http.createContext("/") { x ->
            val allowed = x.requestHeaders.getFirst("Authorization") == "Basic " + Base64.getEncoder().encodeToString("ana:señal".encodeToByteArray())
            last = x.requestMethod
            val body = x.requestBody.readBytes()
            when {
                x.requestURI.path == "/otra" -> { x.responseHeaders.add("Location", "/"); x.sendResponseHeaders(302, -1) }
                !allowed -> x.sendResponseHeaders(401, -1)
                x.requestMethod == "PUT" -> { stored = body; x.sendResponseHeaders(201, -1) }
                stored == null -> x.sendResponseHeaders(404, -1)
                else -> stored!!.let { x.sendResponseHeaders(200, it.size.toLong()); x.responseBody.write(it) }
            }
            x.close()
        }
        http.start()
        try {
            val sent = byteArrayOf(0, -1, 13, 10, 120)
            val url = "http://127.0.0.1:${http.address.port}/partida.json"
            assertEquals(404, RealDav.call(url, "ana", "señal", null).code)
            assertEquals(201, RealDav.call(url, "ana", "señal", sent).code)
            assertArrayEquals(sent, RealDav.call(url, "ana", "señal", null).bytes)
            assertEquals(401, RealDav.call(url, "ana", "otra", null).code)
            assertEquals("DELETE", http.let { RealDav.send("DELETE", url, "ana", "señal"); last })
            for (method in listOf("MKCOL", "MOVE", "PROPFIND")) assertEquals(method, http.let { RealDav.send(method, url, "ana", "señal", "$url.2"); last })
            assertEquals("no sigue redirecciones con la contraseña", 302, RealDav.call(url.replace("partida.json", "otra"), "ana", "señal", null).code)
        } finally {
            http.stop(0)
        }
    }
}
