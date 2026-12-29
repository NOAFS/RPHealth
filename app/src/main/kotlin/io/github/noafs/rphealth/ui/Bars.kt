package io.github.noafs.rphealth.ui

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb

/** El juego se pinta también detrás de las barras del sistema, y sus iconos tienen que verse sobre el tema elegido. */
fun ComponentActivity.edgeToEdge() {
    val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { Palette.isDark }
    enableEdgeToEdge(style, style)
}

@Composable
fun BarIcons(activity: ComponentActivity) {
    val background = Palette.ink.toArgb()
    SideEffect {
        activity.edgeToEdge()
        activity.window.setBackgroundDrawable(ColorDrawable(background))
    }
}
