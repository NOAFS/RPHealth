package io.github.noafs.rphealth

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.CompositionLocalProvider
import io.github.noafs.rphealth.sound.Effect
import io.github.noafs.rphealth.ui.RPHealthTheme
import io.github.noafs.rphealth.ui.BarIcons
import io.github.noafs.rphealth.ui.LocalTap
import io.github.noafs.rphealth.ui.edgeToEdge
import io.github.noafs.rphealth.ui.GameApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: GameViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        edgeToEdge()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val app = application as RPHealthApp
                app.isOpen = true
                model.sound.start()
                try {
                    while (true) {
                        model.refresh()
                        delay(REFRESH_MILLIS)
                    }
                } finally {
                    model.sound.stop()
                    app.isOpen = false
                }
            }
        }
        setContent { RPHealthTheme { BarIcons(this); CompositionLocalProvider(LocalTap provides { model.sound.play(Effect.TAP) }) { GameApp(model) } } }
    }

    private companion object {
        const val REFRESH_MILLIS = 120_000L
    }
}
