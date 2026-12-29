package io.github.noafs.rphealth

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ProviderInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Bundle
import gtd.app.GameCrypto
import io.github.noafs.rphealth.core.Urdimbre
import io.github.noafs.rphealth.link.LinkCrypto
import io.github.noafs.rphealth.link.LinkProblem
import io.github.noafs.rphealth.link.LinkState
import io.github.noafs.rphealth.link.Reading
import io.github.noafs.rphealth.link.UrdimbreLink
import io.github.noafs.rphealth.link.Vault
import io.github.noafs.urdimbre.FakeUrdimbre
import java.security.GeneralSecurityException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSigningInfo

class MemoryVault : Vault {
    var secret: String? = null
    var fails = false
    override fun load(): String? = if (fails) throw GeneralSecurityException() else secret
    override fun save(secret: String) = if (fails) throw GeneralSecurityException() else this.secret = secret
    override fun clear() { secret = null }
}

/** Instala una Urdimbre de mentira en el teléfono de Robolectric. */
fun installUrdimbre(certificate: String = "urdimbre"): FakeUrdimbre {
    val packages = shadowOf(RuntimeEnvironment.getApplication().packageManager)
    val name = UrdimbreLink.PACKAGE
    val app = ApplicationInfo().apply { packageName = name; uid = 10_100 }
    packages.installPackage(
        PackageInfo().apply {
            packageName = name
            applicationInfo = app
            signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also {
                Shadow.extract<ShadowSigningInfo>(it).setSignatures(arrayOf(Signature(certificate.encodeToByteArray())))
            }
            providers = arrayOf(ProviderInfo().apply { packageName = name; this.name = "$name.Game"; authority = UrdimbreLink.AUTHORITY; applicationInfo = app; exported = true })
        },
    )
    val provider = Robolectric.buildContentProvider(FakeUrdimbre::class.java).create(UrdimbreLink.AUTHORITY).get()
    shadowOf(provider).setCallingPackage(RuntimeEnvironment.getApplication().packageName)
    return provider
}

fun daysMessage(day: String, essential: Int) = """
    {"format":"urdimbre game days 1","today":"$day",
     "levels":[{"id":"essential","name":"Esencial"},{"id":"important","name":"Importante"},{"id":"improvement","name":"Opcional"}],
     "days":[{"day":"$day","complete":false,"resting":false,"updated":"2026-03-05T18:40:02Z","counts":{
       "essential":{"planned":3,"done":$essential},"important":{"planned":2,"done":1},"improvement":{"planned":0,"done":0}}}]}
""".trimIndent()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class LinkTest {
    private val context = RuntimeEnvironment.getApplication()
    private val vault = MemoryVault()
    private var link = UrdimbreLink(context, vault)

    private fun connect(urdimbre: FakeUrdimbre) = runBlocking {
        urdimbre.call("test_start", null, null)
        link.pair()
        link.accept((link.state.value as LinkState.Comparing).code)
        urdimbre.call("test_accept", null, null)
        assertTrue(link.checkPairing())
    }

    @Test
    fun `las claves y el codigo coinciden con el codigo real de Urdimbre`() {
        val game = LinkCrypto.Handshake()
        val urdimbre = GameCrypto.Handshake(game.commitment)
        val (ours, ourCode) = game.finish(urdimbre.key, urdimbre.nonce)
        val (theirs, theirCode) = urdimbre.finish(game.key, game.nonce)
        assertEquals(theirCode, ourCode)
        assertArrayEquals(theirs.toGame, ours.toGame)
        assertArrayEquals(theirs.toUrdimbre, ours.toUrdimbre)
        val request = LinkCrypto.nonce()
        assertEquals("días", LinkCrypto.open(ours.toGame, "days", request, GameCrypto.seal(theirs.toGame, "days", request, "días")))
        assertEquals("héroe", GameCrypto.open(theirs.toUrdimbre, "state", request, LinkCrypto.seal(ours.toUrdimbre, "state", request, "héroe")))
    }

    @Test
    fun `una respuesta a otra pregunta o cambiada no se abre`() {
        val key = ByteArray(32) { 7 }
        val request = LinkCrypto.nonce()
        val data = LinkCrypto.seal(key, "days", request, "hola")
        val broken = data.copyOf().also { it[14] = (it[14] + 1).toByte() }
        assertThrows(GeneralSecurityException::class.java) { LinkCrypto.open(key, "days", LinkCrypto.nonce(), data) }
        assertThrows(GeneralSecurityException::class.java) { LinkCrypto.open(key, "state", request, data) }
        assertThrows(GeneralSecurityException::class.java) { LinkCrypto.open(key, "days", request, broken) }
    }

    @Test
    fun `solo se guarda la conexion cuando las dos partes aceptan`() = runBlocking {
        val urdimbre = installUrdimbre()
        urdimbre.call("test_start", null, null)
        link.pair()
        val code = (link.state.value as LinkState.Comparing).code
        assertEquals(urdimbre.call("test_code", null, null)!!.getString("code"), code)
        assertFalse(link.checkPairing())
        urdimbre.call("test_accept", null, null)
        assertFalse("falta aceptar aquí", link.checkPairing())
        assertNull(vault.secret)
        link.accept("otro")
        assertFalse(link.checkPairing())
        link.accept(code)
        assertTrue(link.checkPairing())
        assertNotNull(vault.secret)
        assertEquals(LinkState.Connected(), link.state.value)
    }

    @Test
    fun `lee los dias, tambien despues de cerrar el juego`() = runBlocking {
        val urdimbre = installUrdimbre()
        assertEquals(Reading.Gone, link.readDays())
        connect(urdimbre)
        val message = daysMessage("2026-03-05", 3)
        urdimbre.days = message
        link = UrdimbreLink(context, vault)
        assertEquals(Reading.Days(Urdimbre.readDays(message)), link.readDays())
    }

    @Test
    fun `cada problema se explica y no pierde la conexion si puede ser pasajero`() = runBlocking {
        link.pair()
        assertEquals(LinkState.Off(LinkProblem.NOT_INSTALLED), link.state.value)
        val urdimbre = installUrdimbre()
        link.pair()
        assertEquals(LinkState.Off(LinkProblem.NOT_WAITING), link.state.value)
        urdimbre.failure = "busy"
        link.pair()
        assertEquals(LinkState.Off(LinkProblem.BUSY), link.state.value)
        urdimbre.failure = null
        connect(urdimbre)

        urdimbre.failure = "not_ready"
        assertEquals(Reading.Later, link.readDays())
        urdimbre.failure = "algo nuevo"
        assertEquals(Reading.Later, link.readDays())
        urdimbre.failure = null
        assertEquals("mensaje que no cumple el contrato", Reading.Later, link.readDays())
        assertNotNull(vault.secret)

        urdimbre.call("test_forget", null, null)
        assertEquals(Reading.Gone, link.readDays())
        assertEquals(LinkState.Off(LinkProblem.FORGOTTEN), link.state.value)
        assertNull(vault.secret)
    }

    @Test
    fun `una Urdimbre con otra firma no recibe ni da nada`() = runBlocking {
        connect(installUrdimbre())
        val impostor = installUrdimbre("impostor")
        impostor.days = daysMessage("2026-03-05", 3)
        assertEquals(Reading.Gone, link.readDays())
        assertEquals(LinkState.Connected(LinkProblem.ANOTHER_APP), link.state.value)
        assertEquals("not_paired", answer(UrdimbreLink.PACKAGE).getString("error"))
    }

    private fun answer(caller: String?, method: String = "state", request: ByteArray? = ByteArray(16), text: String? = "{}"): Bundle = link.answer(caller, method, request) { text }

    @Test
    fun `el estado solo sale para Urdimbre conectada`() {
        val urdimbre = installUrdimbre()
        assertEquals("not_paired", answer(UrdimbreLink.PACKAGE).getString("error"))
        connect(urdimbre)
        assertNotNull(answer(UrdimbreLink.PACKAGE).getByteArray("data"))
        assertEquals("not_paired", answer("otra.app").getString("error"))
        assertEquals("not_paired", answer(null).getString("error"))
        assertEquals("bad_request", answer(UrdimbreLink.PACKAGE, request = ByteArray(3)).getString("error"))
        assertEquals("bad_request", answer(UrdimbreLink.PACKAGE, method = "todo").getString("error"))
        assertEquals("not_ready", answer(UrdimbreLink.PACKAGE, text = null).getString("error"))
        link.disconnect()
        assertEquals("not_paired", answer(UrdimbreLink.PACKAGE).getString("error"))
    }

    @Test
    fun `si Keystore no contesta la conexion se conserva y se recupera`() = runBlocking {
        val urdimbre = installUrdimbre()
        connect(urdimbre)
        urdimbre.days = daysMessage("2026-03-05", 3)
        link = UrdimbreLink(context, vault)
        vault.fails = true
        assertEquals(Reading.Later, link.readDays())
        assertEquals(LinkState.Connected(LinkProblem.UNREADABLE), link.state.value)
        vault.fails = false
        assertTrue(link.readDays() is Reading.Days)
        assertEquals(LinkState.Connected(), link.state.value)
    }
}
