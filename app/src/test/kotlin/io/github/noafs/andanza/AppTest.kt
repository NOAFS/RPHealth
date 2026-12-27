package io.github.noafs.andanza

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Recorre la app real de principio a fin. Las capturas quedan en app/build/capturas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w393dp-h851dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val model get() = androidx.lifecycle.ViewModelProvider(rule.activity)[GameViewModel::class.java]

    private fun waitText(text: String) = rule.waitUntil(10_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        val dir = File("build/capturas").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun recorridoCompleto() {
        rule.mainClock.autoAdvance = true
        waitText("¿Quién se pone en camino?")
        rule.onNodeWithText("Zarza").performScrollTo().performClick()
        shot("1-elegir")
        rule.onNodeWithText("Empezar con Zarza").performClick()
        waitText("La Linde")
        rule.onNodeWithText("Este teléfono no tiene Health Connect", substring = true).performScrollTo().assertIsDisplayed()
        shot("2-camino-inicio")

        model.setMadeUpHealth(true)
        rule.waitUntil(10_000) { model.save.value!!.madeUpHealth }
        repeat(6) { model.skipHours(24 * 7) }
        rule.waitUntil(20_000) { model.save.value!!.let { it.clockOffset == 6 * 7 * 24 * 3_600_000L && it.game!!.lastDate == model.today() } }
        waitText("Mientras no estabas")
        shot("3-camino")
        rule.onNodeWithText("Entendido").performScrollTo().performClick()
        rule.onNodeWithText("Encargos").performScrollTo()
        shot("4-camino-hoy")

        rule.onNodeWithText("Héroe").performClick()
        shot("5-heroe")
        rule.onNodeWithText("Qué forjar").performScrollTo()
        rule.onNodeWithText("Audaz").performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.stance.name == "AUDAZ" }
        shot("6-heroe-abajo")

        rule.onNodeWithText("Poblado").performClick()
        shot("7-poblado")
        rule.onNodeWithText("Probar con tareas a mano").performScrollTo().performClick()
        waitText("Tareas de hoy")
        val before = model.save.value!!.game!!.village
        repeat(3) { n ->
            rule.onNodeWithContentDescription("Añadir en tareas de Esencial").performScrollTo().performClick()
            waitText("${n + 1} de 3 hechas")
        }
        assertTrue("el poblado crece", model.save.value!!.game!!.village != before)
        shot("8-tareas")

        rule.onNodeWithText("Crónica").performClick()
        shot("9-cronica")
        rule.onNodeWithText("Ajustes").performClick()
        shot("10-ajustes")
        rule.onNodeWithText("Empezar de nuevo").performScrollTo().performClick()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals("zarza", model.save.value!!.game!!.heroId)
        assertEquals(0, rule.onAllNodesWithText("¿Empezar de nuevo?").fetchSemanticsNodes().size)
    }
}
