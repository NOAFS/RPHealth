package io.github.noafs.rphealth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.ui.RPHealthTheme
import io.github.noafs.rphealth.ui.BarIcons
import io.github.noafs.rphealth.ui.edgeToEdge
import io.github.noafs.rphealth.ui.PrivacyText

/** La abre Health Connect para explicar el uso de cada permiso. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        setContent {
            RPHealthTheme {
                BarIcons(this)
                Surface(Modifier.fillMaxSize()) {
                    PrivacyText(Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(20.dp))
                }
            }
        }
    }
}
