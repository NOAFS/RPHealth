package io.github.noafs.andanza

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.noafs.andanza.ui.AndanzaTheme
import io.github.noafs.andanza.ui.BarIcons
import io.github.noafs.andanza.ui.edgeToEdge
import io.github.noafs.andanza.ui.GameApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    model.refresh()
                    delay(REFRESH_MILLIS)
                }
            }
        }
        setContent { AndanzaTheme { BarIcons(this); GameApp(model) } }
    }

    private companion object {
        const val REFRESH_MILLIS = 120_000L
    }
}
