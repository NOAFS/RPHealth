package io.github.noafs.andanza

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
import io.github.noafs.andanza.ui.AndanzaTheme
import io.github.noafs.andanza.ui.BarIcons
import io.github.noafs.andanza.ui.edgeToEdge
import io.github.noafs.andanza.ui.PrivacyText

/** La abre Health Connect para explicar el uso de cada permiso. */
class PrivacyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        setContent {
            AndanzaTheme {
                BarIcons(this)
                Surface(Modifier.fillMaxSize()) {
                    PrivacyText(Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(20.dp))
                }
            }
        }
    }
}
