package io.github.noafs.rphealth

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import io.github.noafs.rphealth.data.OptionalAccess
import io.github.noafs.rphealth.data.HealthConnectSource
import io.github.noafs.rphealth.ui.RPHealthTheme
import io.github.noafs.rphealth.ui.CalmCard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "es-w393dp-h851dp-xhdpi")
class CalmCardTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `la meditacion de otras apps es opcional y va aparte`() {
        assertEquals("android.permission.health.READ_MINDFULNESS", HealthConnectSource.CALM)
        assertFalse("no hace falta para estar conectado", HealthConnectSource.CALM in HealthConnectSource.PERMISSIONS)
        var calm by mutableStateOf(OptionalAccess.OFF)
        rule.runOnUiThread { rule.activity.setContent { RPHealthTheme { CalmCard(calm) {} } } }
        rule.onNodeWithText("Permitir").assertIsDisplayed()
        File("build/capturas").apply { mkdirs() }.resolve("meditacion.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        calm = OptionalAccess.ON
        rule.onNodeWithText("Permitir").assertDoesNotExist()
        calm = OptionalAccess.UNAVAILABLE
        rule.onNodeWithText("Meditación de otras apps").assertDoesNotExist()
    }
}
