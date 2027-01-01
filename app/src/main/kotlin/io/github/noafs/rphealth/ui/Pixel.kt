package io.github.noafs.rphealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/** Esquinas en escalera de dos peldaños, en vez de redondeadas. */
class PixelCorners(a: CornerSize, b: CornerSize, c: CornerSize, d: CornerSize) : CornerBasedShape(a, b, c, d) {
    constructor(size: Dp) : this(CornerSize(size), CornerSize(size), CornerSize(size), CornerSize(size))

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) = PixelCorners(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(size: Size, topStart: Float, topEnd: Float, bottomEnd: Float, bottomStart: Float, layoutDirection: LayoutDirection): Outline {
        val (w, h) = size
        val s = floor(topStart / 2)
        if (s < 1) return Outline.Rectangle(Rect(Offset.Zero, size))
        return Outline.Generic(
            Path().apply {
                moveTo(2 * s, 0f)
                listOf(
                    w - 2 * s to 0f, w - 2 * s to s, w - s to s, w - s to 2 * s, w to 2 * s,
                    w to h - 2 * s, w - s to h - 2 * s, w - s to h - s, w - 2 * s to h - s, w - 2 * s to h,
                    2 * s to h, 2 * s to h - s, s to h - s, s to h - 2 * s, 0f to h - 2 * s,
                    0f to 2 * s, s to 2 * s, s to s, 2 * s to s,
                ).forEach { (x, y) -> lineTo(x, y) }
                close()
            },
        )
    }
}

val pixelCorners = PixelCorners(6.dp)

/** La acción principal de una tarjeta. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PixelButton(text, modifier, enabled, Palette.ochre, Palette.onAccent, Palette.parchment, onClick)

@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    PixelButton(text, modifier, enabled, Palette.cardHigh, Palette.parchment, Palette.line, onClick)

@Composable
private fun PixelButton(text: String, modifier: Modifier, enabled: Boolean, fill: Color, ink: Color, edge: Color, onClick: () -> Unit) {
    Surface(
        tapped(onClick), modifier.minimumInteractiveComponentSize().border(2.dp, if (enabled) edge else Palette.cardHigh, pixelCorners),
        enabled = enabled, shape = pixelCorners, color = if (enabled) fill else Palette.card, contentColor = if (enabled) ink else Palette.muted,
    ) {
        Box(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Una opción de una lista corta. */
@Composable
fun Choice(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        modifier.minimumInteractiveComponentSize().border(2.dp, if (selected) Palette.ochre else Palette.line, pixelCorners)
            .selectable(selected, role = Role.RadioButton, onClick = tapped(onClick)),
        shape = pixelCorners, color = if (selected) Palette.cardHigh else Palette.card, contentColor = if (selected) Palette.ochre else Palette.parchment,
    ) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val tap = LocalTap.current
    Canvas(modifier.minimumInteractiveComponentSize().toggleable(checked, role = Role.Switch, onValueChange = { tap(); onChange(it) }).size(48.dp, 26.dp)) {
        val line = 2.dp.toPx()
        drawRect(if (checked) Palette.moss else Palette.line)
        drawRect(if (checked) Palette.moss else Palette.ink, Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line))
        val knob = size.height - 4 * line
        drawRect(if (checked) Palette.onAccent else Palette.muted, Offset(if (checked) size.width - knob - 2 * line else 2 * line, 2 * line), Size(knob, knob))
    }
}

/** Casilla de selección única, solo dibujo: quien la contiene es quien se toca. */
@Composable
fun PickMark(selected: Boolean) {
    Canvas(Modifier.size(20.dp)) {
        val line = 2.dp.toPx()
        drawRect(if (selected) Palette.ochre else Palette.line)
        drawRect(Palette.ink, Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line))
        if (selected) drawRect(Palette.ochre, Offset(3 * line, 3 * line), Size(size.width - 6 * line, size.height - 6 * line))
    }
}

/** Barra partida en bloques. Un poco de progreso siempre enciende uno. */
@Composable
fun BlockBar(fraction: Float, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val line = 2.dp.toPx()
        drawRect(Palette.line)
        drawRect(Palette.ink, Offset(line, line), Size(size.width - 2 * line, size.height - 2 * line))
        val inner = size.width - 3 * line
        val count = (inner / 10.dp.toPx()).toInt()
        val block = inner / count
        val lit = if (fraction <= 0f) 0 else max(1, floor(fraction * count + 1e-4f).toInt())
        for (i in 0 until lit) {
            val left = ceil(1.5f * line + i * block + line / 2)
            drawRect(color, Offset(left, 2 * line), Size(floor(block - line), size.height - 4 * line))
        }
    }
}

/** Barra de las que se cuentan de una en una: flechas o puntos. Una casilla por cada una, llena o vacía. */
@Composable
fun CellBar(value: Int, max: Int, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(16.dp)) {
        val line = 2.dp.toPx()
        val cell = (size.width + line) / max
        for (i in 0 until max) {
            val left = floor(i * cell)
            val wide = floor(cell - line)
            drawRect(Palette.line, Offset(left, 0f), Size(wide, size.height))
            drawRect(if (i < value) color else Palette.ink, Offset(left + line, line), Size(wide - 2 * line, size.height - 2 * line))
        }
    }
}

/** Barra que se arrastra o se toca, de [min] a [max]. A cero se ve apagada. */
@Composable
fun PixelSlider(value: Int, max: Int, label: String, reading: String, min: Int = 0, onChange: (Int) -> Unit) {
    val now by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    fun set(n: Float) { val next = ceil(n - if (min > 0) 0f else 0.5f).toInt().coerceIn(min, max); if (next != now) change(next) }
    Canvas(
        Modifier.fillMaxWidth().height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = reading
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceAtLeast(min).toFloat(), min.toFloat()..max.toFloat(), max - min - 1)
                setProgress { set(it); true }
            }
            .pointerInput(max) { detectTapGestures { set(it.x / size.width * max) } }
            .pointerInput(max) { detectHorizontalDragGestures { touch, _ -> touch.consume(); set(touch.position.x / size.width * max) } },
    ) {
        val line = 2.dp.toPx()
        val block = size.width / max
        val tall = 14.dp.toPx()
        for (i in 0 until max) drawRect(if (i < value) Palette.ochre else Palette.line, Offset(ceil(i * block + line / 2), (size.height - tall) / 2), Size(floor(block - line), tall))
        val knob = Size(16.dp.toPx(), 30.dp.toPx())
        val at = Offset(floor((value * block - knob.width / 2).coerceIn(0f, size.width - knob.width)), floor((size.height - knob.height) / 2))
        drawRect(if (value > 0) Palette.parchment else Palette.muted, at, knob)
        drawRect(if (value > 0) Palette.ochre else Palette.card, at + Offset(line, line), Size(knob.width - 2 * line, knob.height - 2 * line))
    }
}

/** Línea hecha de cuadrados alineados a una rejilla. */
fun DrawScope.pixelLine(color: Color, from: Offset, to: Offset, unit: Float) {
    val steps = max(1, (max(abs(to.x - from.x), abs(to.y - from.y)) / unit).roundToInt())
    for (i in 0..steps) {
        val x = from.x + (to.x - from.x) * i / steps
        val y = from.y + (to.y - from.y) * i / steps
        drawRect(color, Offset(floor(x / unit) * unit, floor(y / unit) * unit), Size(unit, unit))
    }
}

@Composable
fun RowScope.NavItem(tab: String, icon: String, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) Palette.ochre else Palette.muted
    Column(
        Modifier.weight(1f).selectable(selected, role = Role.Tab, onClick = tapped(onClick)).padding(top = 10.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SpriteImage(navIcons.getValue(icon), Tint(color, color, color), Modifier.size(30.dp))
        Label(tab, Modifier.padding(top = 4.dp), color)
        Canvas(Modifier.padding(top = 2.dp).size(18.dp, 3.dp)) { if (selected) drawRect(Palette.ochre) }
    }
}
