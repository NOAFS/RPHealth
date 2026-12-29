package io.github.noafs.rphealth

import io.github.noafs.rphealth.reading.Answer
import io.github.noafs.rphealth.reading.Hardcover
import io.github.noafs.rphealth.reading.ReadingProblem
import io.github.noafs.rphealth.reading.ReadingState
import io.github.noafs.rphealth.reading.Web
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

val fakeHardcover = FakeHardcover()

/** Contesta como dice la documentación de Hardcover. */
class FakeHardcover : Web {
    var read = 100
    var finished: String? = null
    var token = "hc_pat_prueba"
    var refresh = "r0"
    var pending = 0
    var offline = false
    var refuse: String? = null
    val asked = mutableListOf<String>()

    override fun post(url: String, type: String, body: String, token: String?): Answer {
        asked += "${url.removePrefix("https://api.hardcover.app")} $body"
        if (offline) throw IOException("sin red")
        return when (url) {
            "https://api.hardcover.app/oauth2/device" -> Answer(200, """{"device_code":"d&1","user_code":"ABCD-1234","verification_uri":"https://hardcover.app/link","verification_uri_complete":"https://hardcover.app/link?code=ABCD-1234","expires_in":900,"interval":5}""")
            "https://api.hardcover.app/oauth2/token" -> when {
                refuse != null -> Answer(400, """{"error":"$refuse"}""")
                pending-- > 0 -> Answer(400, """{"error":"authorization_pending"}""")
                "grant_type=refresh_token" in body && "refresh_token=$refresh" !in body -> Answer(400, """{"error":"invalid_grant"}""")
                else -> {
                    refresh = "r${refresh.drop(1).toInt() + 1}"
                    this.token = "hc_at_$refresh"
                    Answer(200, """{"access_token":"${this.token}","refresh_token":"$refresh","expires_in":604800,"token_type":"Bearer"}""")
                }
            }
            "https://api.hardcover.app/v1/graphql" -> if (token != this.token) Answer(401, """{"error":"invalid_token"}""") else Answer(
                200,
                """{"data":{"me":[{"user_books":[
                {"status_id":2,"book":{"id":7,"title":"El \"libro\"","pages":300},"edition":{"pages":320,"audio_seconds":null},"user_book_reads":[{"id":70,"progress_pages":$read,"progress_seconds":null,"started_at":"2026-01-02","finished_at":${finished?.let { "\"$it\"" }},"finished_at_precision":1}]},
                {"status_id":3,"book":{"id":8,"title":"Oído","pages":null},"edition":{"pages":null,"audio_seconds":36000},"user_book_reads":[{"id":80,"progress_pages":null,"progress_seconds":1200,"started_at":null,"finished_at":"2020-01-01","finished_at_precision":3}]},
                {"book":{"id":9,"title":"Sin nada","pages":null},"edition":null,"user_book_reads":[]}]}]}}""",
            )
            else -> Answer(200, "")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class HardcoverTest {
    private val web = FakeHardcover()
    private val vault = MemoryVault()
    private var now = 1_000_000L
    private fun hardcover() = Hardcover(vault, web, "juego", { now }) { now += it }

    @Test
    fun `entra con el codigo y lee los libros`() = runBlocking {
        web.pending = 2
        val h = hardcover()
        assertTrue(h.signIn())
        assertTrue(web.asked.first().contains("scope=read%3Ame%3Acontent+read%3Alibrary"))
        assertTrue(web.asked.any { "device_code=d%261" in it })
        web.finished = "2026-02-03"
        val books = h.read()!!
        assertEquals(listOf("70", "80"), books.map { it.id })
        books[0].run { assertEquals(listOf<Any?>("7", "El \"libro\"", 320, 100.0, "2026-01-02", "2026-02-03"), listOf(bookId, title, pages, read, startedOn, finishedOn)) }
        books[1].run { assertEquals("dos minutos por página", listOf<Any?>(300, 10.0, null), listOf(pages, read, finishedOn)) }
        assertNull("no pregunta sin parar", h.read())
    }

    @Test
    fun `renueva la clave y sigue conectado al abrir otra vez`() = runBlocking {
        assertTrue(hardcover().signIn())
        now += 8 * 86_400_000L
        val again = hardcover().apply { open() }
        assertEquals(ReadingState.Connected(), again.state.value)
        assertEquals(2, again.read()!!.size)
        assertEquals("r2", web.refresh)
        assertTrue("guarda la nueva", vault.load()!!.contains("\"r2\""))
        web.token = "otra"
        now += 3_600_000
        assertEquals("también si la rechaza antes de tiempo", 2, again.read()!!.size)
    }

    @Test
    fun `sin red no pierde la conexion y si caduca lo dice`() = runBlocking {
        val h = hardcover().apply { signIn() }
        web.offline = true
        assertNull(h.read())
        assertEquals(ReadingState.Connected(ReadingProblem.OFFLINE), h.state.value)
        web.offline = false
        assertEquals(2, h.read()!!.size)
        web.refresh = "r9"
        now += 8 * 86_400_000L
        assertNull(h.read())
        assertEquals(ReadingState.Connected(ReadingProblem.EXPIRED), h.state.value)
    }

    @Test
    fun `una negativa o una clave mala no conectan`() = runBlocking {
        web.refuse = "access_denied"
        val h = hardcover()
        assertFalse(h.signIn())
        assertEquals(ReadingState.Off(ReadingProblem.REFUSED), h.state.value)
        assertFalse(h.useKey("mala"))
        assertEquals(ReadingState.Off(ReadingProblem.BAD_KEY), h.state.value)
        assertFalse("ni con saltos de línea", h.useKey("a\nb"))
        assertTrue(h.useKey(" Bearer hc_pat_prueba \n"))
        assertEquals(2, h.read()!!.size)
    }

    @Test
    fun `desconectar olvida y avisa`() = runBlocking {
        val h = hardcover().apply { signIn(); disconnect() }
        assertNull(vault.load())
        assertEquals(ReadingState.Off(), h.state.value)
        assertTrue(web.asked.last().startsWith("/oauth2/revoke") && "token=r1" in web.asked.last())
        assertNull(h.read())
    }
}
