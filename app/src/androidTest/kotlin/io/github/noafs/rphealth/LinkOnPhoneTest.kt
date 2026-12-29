package io.github.noafs.rphealth

import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.noafs.rphealth.core.Urdimbre
import io.github.noafs.rphealth.link.KeystoreVault
import io.github.noafs.rphealth.link.LinkProblem
import io.github.noafs.rphealth.link.LinkState
import io.github.noafs.rphealth.link.Reading
import io.github.noafs.rphealth.link.UrdimbreLink
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Con Android de verdad: dos apps y dos procesos, Keystore y la identidad que da el sistema a quien llama. */
@RunWith(AndroidJUnit4::class)
class LinkOnPhoneTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RPHealthApp

    private fun urdimbre(method: String, arg: String? = null): Bundle =
        app.contentResolver.call(Uri.parse("content://${UrdimbreLink.AUTHORITY}"), method, arg, null)!!

    private fun shell(command: String): String {
        val out = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(out).use { it.readBytes().decodeToString() }
    }

    @Test
    fun conecta_lee_y_deja_leer() = runBlocking {
        val message = """{"format":"urdimbre game days 1","today":"2026-03-05","levels":[{"id":"essential","name":"Esencial"}],
            "days":[{"day":"2026-03-05","complete":false,"resting":false,"updated":"2026-03-05T18:40:02Z","counts":{"essential":{"planned":3,"done":2}}}]}"""
        app.repository.start("zarza", "Zarza")
        val link = app.link
        link.disconnect()
        urdimbre("test_start")
        link.pair()
        val code = (link.state.value as LinkState.Comparing).code
        assertEquals(urdimbre("test_code").getString("code"), code)
        assertEquals("not_paired", urdimbre("test_state", app.packageName).getString("state"))
        link.accept(code)
        assertFalse(link.checkPairing())
        urdimbre("test_accept")
        assertTrue(link.checkPairing())

        urdimbre("test_days", message)
        // Otra instancia obliga a leer las claves guardadas con Keystore.
        val file = File(app.noBackupFilesDir, "urdimbre")
        assertEquals(Reading.Days(Urdimbre.readDays(message)), UrdimbreLink(app, KeystoreVault(file)).readDays())
        assertFalse("las claves no están en claro", file.readBytes().decodeToString().contains("toGame"))

        assertTrue(urdimbre("test_state", app.packageName).getString("state")!!.contains("\"name\":\"Zarza\""))
        val stranger = shell("content call --uri content://${app.packageName}.urdimbre --method state")
        assertTrue(stranger + shell("logcat -d -s RPHealth:W"), stranger.contains("not_paired") && !stranger.contains("data="))

        urdimbre("test_forget")
        assertEquals(Reading.Gone, link.readDays())
        assertEquals(LinkState.Off(LinkProblem.FORGOTTEN), link.state.value)
        assertFalse(file.exists())
        assertEquals("not_paired", urdimbre("test_state", app.packageName).getString("state"))
    }

    @Test
    fun la_app_se_abre() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            runBlocking { delay(3_000) }
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }
}
