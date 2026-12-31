package io.github.noafs.rphealth.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint as TextPaint
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import io.github.noafs.rphealth.R
import io.github.noafs.rphealth.core.DayBar
import io.github.noafs.rphealth.core.Drawing
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Glances
import io.github.noafs.rphealth.core.Line
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.tr
import io.github.noafs.rphealth.ui.Inks
import io.github.noafs.rphealth.ui.Sprite
import io.github.noafs.rphealth.ui.Tint
import io.github.noafs.rphealth.ui.drawing
import io.github.noafs.rphealth.ui.glanceIcons
import io.github.noafs.rphealth.ui.grays
import io.github.noafs.rphealth.ui.habit
import io.github.noafs.rphealth.ui.dressed
import io.github.noafs.rphealth.ui.EASY_SCALE
import io.github.noafs.rphealth.ui.heroTints
import io.github.noafs.rphealth.ui.of
import io.github.noafs.rphealth.ui.outfit
import io.github.noafs.rphealth.ui.pieces
import io.github.noafs.rphealth.ui.sprite
import java.time.LocalDate
import java.util.Date
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Lo que enseñan los widgets, dibujado entero con los píxeles y las letras del juego. Las medidas van en dp. */
class Face(private val context: Context, private val engine: Engine, private val s: GameState?, private val now: Long, private val inks: Inks, private val isQuiet: Boolean, private val isEasy: Boolean, private val radius: Float) {
    private val glances = Glances(engine)
    private val today: LocalDate = engine.dateOf(now)
    private val arcade = ResourcesCompat.getFont(context, R.font.press_start_2p) ?: Typeface.MONOSPACE
    private val plain = ResourcesCompat.getFont(context, if (isEasy) R.font.atkinson_hyperlegible else R.font.vt323) ?: Typeface.MONOSPACE

    /** Con el juego sin abrir hoy, lo que falta por hacer no se sabe. */
    private val isOld = s != null && s.lastDate < today.toString()

    private fun Line.shown() = if (isQuiet) quiet else text

    private fun suggestion(s: GameState): Line =
        if (isOld) tr("Abre el juego y verás lo de hoy.", "Open the game to see today.").let { Line(it, it, Drawing.ROAD) } else glances.suggestion(s, today)

    private fun praise(s: GameState): Line = glances.praise(s, today, (now / TURN_MILLIS).toInt())

    private fun gained(s: GameState): List<String> = glances.gained(s, today).map { it.shown() }
        .ifEmpty { listOf(if (isOld) tr("Abre el juego y verás lo de hoy", "Open the game to see today") else tr("Hoy, nada todavía", "Nothing yet today")) }

    /** Lo mismo, para quien no ve la pantalla. */
    fun reading(kind: WidgetKind): String {
        val s = s ?: return START
        fun hero() = "${s.heroName}. ${gained(s).joinToString(". ")}."
        fun habits() = glances.habits(s, today).filter { it.done >= 1 }.joinToString { it.metric.habit }.let { if (it.isEmpty()) "" else tr("Hecho hoy: $it. ", "Done today: $it. ") }
        return when (kind) {
            WidgetKind.HERO -> hero()
            WidgetKind.TODAY -> habits() + suggestion(s).shown()
            WidgetKind.PRAISE -> praise(s).shown()
            WidgetKind.BIG -> "${hero()} ${habits()}${praise(s).shown()}"
            WidgetKind.DAY -> "${hero()} ${habits()}${suggestion(s).shown()}"
        }
    }

    fun draw(kind: WidgetKind, width: Float, height: Float, scale: Float): Bitmap {
        val bitmap = createBitmap(max(1, (width * scale).toInt()), max(1, (height * scale).toInt()))
        val size = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
        CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), size) { Pen(this, scale).face(kind, width, height) }
        return bitmap
    }

    private fun Pen.face(kind: WidgetKind, width: Float, height: Float) {
        frame(width, height)
        // Con esquinas muy curvas, lo de dentro se aparta un poco de ellas.
        val pad = PAD + max(0f, radius - 16) / 3
        val box = Box(pad, pad, width - 2 * pad, height - 2 * pad)
        if (s == null) return phrase(Line(START, START, Drawing.ROAD), box)
        when (kind) {
            WidgetKind.HERO -> hero(s, box)
            WidgetKind.TODAY -> {
                val icons = min(46f, box.h * 0.4f)
                habits(s, box.top(icons))
                phrase(suggestion(s), box.below(icons + GAP), withDrawing = false)
            }
            WidgetKind.PRAISE -> phrase(praise(s), box)
            WidgetKind.BIG -> {
                val top = min(76f, box.h * 0.42f)
                val icons = min(44f, box.h * 0.2f)
                portrait(s, box.top(top))
                habits(s, box.below(top + GAP).top(icons))
                phrase(praise(s), box.below(top + icons + 2 * GAP))
            }
            WidgetKind.DAY -> {
                val icons = min(40f, box.h * 0.19f)
                val words = min(56f, box.h * 0.25f)
                val top = box.h - icons - words - 2 * GAP
                hero(s, box.top(top))
                habits(s, box.below(top + GAP).top(icons))
                phrase(suggestion(s), box.below(top + icons + 2 * GAP), withDrawing = false)
            }
        }
        if (kind != WidgetKind.PRAISE && !isOld && now - s.lastTick > STALE_MILLIS) stamp(s.lastTick, box)
    }

    /** Bajo, el dibujo a un lado y la semana al otro. Alto, uno encima de otro y además el último mes. */
    private fun Pen.hero(s: GameState, box: Box) {
        if (box.h < TALL) {
            val left = if (box.w < NARROW) box.w * 0.35f else min(box.w * 0.52f, 190f)
            portrait(s, box.copy(w = left))
            return week(s, Box(box.x + left + GAP, box.y, box.w - left - GAP, box.h))
        }
        val top = min(76f, box.h * 0.36f)
        portrait(s, box.top(top))
        val rest = box.below(top + GAP)
        val half = (rest.h - GAP) / 2
        week(s, rest.top(half))
        month(s, rest.below(half + GAP))
    }

    private fun Pen.portrait(s: GameState, box: Box) {
        // Si apenas hay sitio, solo el dibujo.
        val isAlone = box.w < 90
        val h = min(min(box.h, 82f), box.w * (if (isAlone) 1f else 0.45f) * 24 / 20)
        val w = h * 20 / 24
        rect(inks.backdrop, box.x, box.y, w, h)
        image(dressed(outfit(engine, s, engine.monsterAt(s.stage).style)).sprite, heroTints[s.heroId] ?: heroTints.values.first(), Box(box.x + 3, box.y + 3, w - 6, h - 6), isPicture = true)
        if (isAlone) return
        val x = box.x + w + GAP
        val name = line(s.heroName, arcade, inks.ochre, x, box.y, box.w - w - GAP, 11f)
        val lines = gained(s)
        val rest = Box(x, box.y + name + 4, box.w - w - GAP, h - name - 4)
        if (lines.size == 1) return paragraph(lines.single(), inks.parchment, rest)
        val each = min(19f, rest.h / lines.size)
        lines.forEachIndexed { i, text -> line(text, plain, inks.parchment, x, rest.y + i * each, rest.w, each) }
    }

    private fun Pen.week(s: GameState, box: Box) {
        val bars = glances.bars(s, today, 7)
        val days = tr("LMXJVSD", "MTWTFSS")
        val letters = 14f
        chart(bars, box.copy(h = box.h - letters), 4f)
        val each = box.w / bars.size
        bars.forEachIndexed { i, b ->
            val isToday = i == bars.lastIndex
            line(days[b.date.dayOfWeek.value - 1].toString(), plain, if (isToday) inks.ochre else inks.muted, box.x + i * each, box.y + box.h - letters + 1, each, 15f, isCentered = true)
        }
    }

    private fun Pen.month(s: GameState, box: Box) {
        val title = line(tr("Últimas 4 semanas", "Last 4 weeks"), plain, inks.muted, box.x, box.y, box.w, 15f)
        chart(glances.bars(s, today, 28), box.below(title + 2), 3f)
    }

    /** Un bloque del color de cada hábito por cada poco que se ha hecho. La estrella señala los días en que pasó algo grande. */
    private fun Pen.chart(bars: List<DayBar>, box: Box, block: Float) {
        val each = box.w / bars.size
        val star = min(9f, each)
        val count = max(1, ((box.h - star - 2) / block).toInt())
        val most = max(1.0, bars.maxOf { it.total })
        bars.forEachIndexed { i, b ->
            val x = box.x + i * each
            val w = each - max(1.5f, each * 0.2f)
            rect(inks.line, x, box.y + box.h - 1, w, 1f)
            val blocks = share(b.parts, max(b.parts.size, (b.total / most * count).toInt()).coerceAtMost(count))
            blocks.forEachIndexed { n, m ->
                val piece = w / inks.pieces(m)
                repeat(inks.pieces(m)) { rect(inks.of(m), x + it * piece, box.y + box.h - 2 - (n + 1) * block + 1, if (inks.pieces(m) == 1) w else piece - 1, block - 1) }
            }
            if (b.marks.isNotEmpty()) image(STAR, Tint(inks.ochre, inks.ochre, inks.ochre), Box(x + (w - star) / 2, box.y + box.h - 3 - blocks.size * block - star, star, star))
        }
    }

    /** Reparte [count] bloques según lo que pesa cada hábito. Mientras quepan, ninguno se queda sin el suyo. */
    private fun share(parts: Map<Metric, Double>, count: Int): List<Metric> {
        val given = parts.keys.associateWith { 0 }.toMutableMap()
        repeat(count) { parts.maxByOrNull { (m, v) -> given.getValue(m).let { if (it == 0) v + parts.size else v / (it + 1) } }?.let { given[it.key] = given.getValue(it.key) + 1 } }
        return given.flatMap { (m, n) -> List(n) { m } }
    }

    /** Encendido, hecho. Con algo de barra, a medias. */
    private fun Pen.habits(s: GameState, box: Box) {
        val habits = glances.habits(s, today)
        val each = min(box.w / habits.size, box.h * 1.5f)
        habits.forEachIndexed { i, h ->
            val side = min(box.h, each - 4)
            val x = box.x + i * each
            val y = box.y + (box.h - side) / 2
            val isDone = h.done >= 1
            val hue = inks.of(h.metric)
            rect(if (isDone) hue else inks.line, x, y, side, side)
            if (!isDone) rect(inks.cardHigh, x + 1.5f, y + 1.5f, side - 3, side - 3)
            val color = if (isDone) inks.onAccent else if (h.done > 0) hue else inks.muted
            image(glanceIcons.getValue(h.metric.drawing), Tint(color, color, color), Box(x + 5, y + 4, side - 10, side - 11))
            if (!isDone && h.done > 0) rect(hue, x + 4, y + side - 5.5f, max(2f, (side - 8) * h.done.toFloat()), 2.5f)
        }
    }

    private fun Pen.phrase(line: Line, box: Box, withDrawing: Boolean = true) {
        if (!withDrawing) return paragraph(line.shown(), inks.parchment, box)
        val side = min(min(box.h, 46f), box.w * 0.25f)
        val y = box.y + (box.h - side) / 2
        rect(inks.cardHigh, box.x, y, side, side)
        val color = when (line.drawing) {
            Drawing.STEPS, Drawing.MISSION, Drawing.ROAD, Drawing.EXERCISE -> inks.moss
            Drawing.BOSS -> inks.clay
            Drawing.LEVEL -> inks.ochre
            Drawing.SPELL, Drawing.CALM, Drawing.SLEEP -> inks.violet
            Drawing.RUN, Drawing.READING -> inks.sky
        }
        image(glanceIcons.getValue(line.drawing), Tint(color, color, color), Box(box.x + 5, y + 5, side - 10, side - 10))
        paragraph(line.shown(), inks.parchment, Box(box.x + side + GAP, box.y, box.w - side - GAP, box.h))
    }

    /** De cuándo es lo que se ve, si ya tiene unas horas. */
    private fun Pen.stamp(time: Long, box: Box) {
        val text = DateFormat.getTimeFormat(context).format(Date(time))
        val w = widthOf(text, plain, 13f)
        rect(inks.card, box.x + box.w - w - 2, box.y - 6, w + 4, 13f)
        line(text, plain, inks.muted, box.x + box.w - w, box.y - 7, w + 2, 13f)
    }

    /** Escribe y dibuja en dp sobre píxeles enteros. */
    private inner class Pen(private val scope: DrawScope, private val scale: Float) {
        private val paint = TextPaint().apply { isAntiAlias = true }

        fun rect(color: Color, x: Float, y: Float, w: Float, h: Float) {
            if (w <= 0 || h <= 0) return
            val left = floor(x * scale)
            val top = floor(y * scale)
            scope.drawRect(color, Offset(left, top), Size(max(1f, floor((x + w) * scale) - left), max(1f, floor((y + h) * scale) - top)))
        }

        /** El marco de las tarjetas del juego. La escalera de las esquinas va por dentro de la curva con la que recorta Android. */
        fun frame(w: Float, h: Float) {
            val step = 3f
            val rows = ceil(radius / step).toInt()
            // Lo que se mete cada peldaño, de arriba abajo.
            fun inset(row: Int): Float = if (row >= rows) 0f else (radius - row * step).let { up -> ceil((radius - sqrt(max(0f, radius * radius - up * up))) / step) * step }
            fun fill(color: Color, edge: Float) {
                for (row in 0..rows) {
                    // Por dentro, el borde sigue también el peldaño de arriba.
                    val x = if (edge == 0f) inset(row) else max(inset(row) + edge, if (row == 0) w else inset(row - 1))
                    val y = max(edge, row * step)
                    val tall = if (row == rows) h - 2 * y else (row + 1) * step - y
                    if (x >= w / 2) continue
                    rect(color, x, y, w - 2 * x, tall)
                    if (row < rows) rect(color, x, h - y - tall, w - 2 * x, tall)
                }
            }
            fill(inks.line, 0f)
            fill(inks.card, 2f)
        }

        /** En el centro y tan grande como quepa. Los dibujos con sus propios colores van en grises en tinta electrónica. */
        fun image(s: Sprite, tint: Tint, box: Box, isPicture: Boolean = false) {
            if (box.w <= 0 || box.h <= 0) return
            // En píxeles enteros si caben al menos dos por punto: más pequeño, importa más llenar el sitio.
            val exact = min(box.w * scale / s.width, box.h * scale / s.height)
            val pixel = if (exact >= 2) floor(exact) else exact
            val at = Offset(floor((box.x + box.w / 2) * scale - s.width * pixel / 2), floor((box.y + box.h / 2) * scale - s.height * pixel / 2))
            val isGray = isPicture && inks.isGray
            val canvas = scope.drawContext.canvas
            if (isGray) canvas.saveLayer(Rect(Offset.Zero, scope.size), Paint().apply { colorFilter = grays })
            scope.sprite(s, tint, at, pixel)
            if (isGray) canvas.restore()
        }

        fun widthOf(text: String, face: Typeface, size: Float): Float = paint.run { typeface = face; textSize = sized(face, size); measureText(text) / scale }

        /** El tamaño con el que se pide cada letra para que ocupe [size] de alto. */
        private fun sized(face: Typeface, size: Float) = size * scale * if (isEasy && face == plain) EASY_SCALE else 1f

        /** Una línea que se encoge si no cabe. Devuelve lo que ocupa de alto. */
        fun line(text: String, face: Typeface, color: Color, x: Float, y: Float, w: Float, size: Float, isCentered: Boolean = false): Float {
            val fit = min(size, size * w / max(1f, widthOf(text, face, size)))
            val shown = if (fit >= SMALLEST || text.length < 4) text else cut(text, face, w)
            val real = if (fit >= SMALLEST || text.length < 4) fit else SMALLEST
            val left = if (isCentered) x + (w - widthOf(shown, face, real)) / 2 else x
            write(shown, face, color, left, y, real)
            return size
        }

        private fun cut(text: String, face: Typeface, w: Float) = text.indices.reversed().map { text.take(it).trimEnd() + "…" }.firstOrNull { widthOf(it, face, SMALLEST) <= w } ?: "…"

        private fun write(text: String, face: Typeface, color: Color, x: Float, y: Float, size: Float) {
            paint.typeface = face
            paint.textSize = sized(face, size)
            paint.color = color.toArgb()
            scope.drawContext.canvas.nativeCanvas.drawText(text, x * scale, y * scale - paint.fontMetrics.ascent, paint)
        }

        /** Varias líneas, con la letra más grande que quepa, centradas a lo alto. */
        fun paragraph(text: String, color: Color, box: Box) {
            val largest = (box.h / 4).coerceIn(LARGEST, LARGEST * 1.4f) * min(1.3f, context.resources.configuration.fontScale)
            var size = largest
            var lines = wrap(text, box.w, size)
            while (size > SMALLEST && (lines.size * size > box.h || lines.any { widthOf(it, plain, size) > box.w })) {
                size -= 1
                lines = wrap(text, box.w, size)
            }
            val most = max(1, (box.h / size).toInt())
            if (lines.size > most) lines = lines.take(most - 1) + cut(lines.drop(most - 1).joinToString(" ") + "  ", plain, box.w)
            val top = box.y + max(0f, (box.h - lines.size * size) / 2)
            lines.forEachIndexed { i, l -> write(l, plain, color, box.x, top + i * size, size) }
        }

        private fun wrap(text: String, w: Float, size: Float): List<String> = text.split(' ').fold(emptyList()) { lines, word ->
            val longer = lines.lastOrNull()?.let { "$it $word" }
            if (longer != null && widthOf(longer, plain, size) <= w) lines.dropLast(1) + longer else lines + word
        }
    }

    private data class Box(val x: Float, val y: Float, val w: Float, val h: Float) {
        fun top(height: Float) = copy(h = height)
        fun below(height: Float) = copy(y = y + height, h = h - height)
    }

    private companion object {
        const val PAD = 10f
        const val GAP = 7f

        /** Desde esta altura cabe también el último mes. */
        const val TALL = 160f
        const val NARROW = 230f
        const val LARGEST = 21f
        const val SMALLEST = 11f

        /** Cada cuánto cambia la frase de «Bien hecho», si hay varias. */
        const val TURN_MILLIS = 4 * 3_600_000L
        const val STALE_MILLIS = 3 * 3_600_000L
        val START get() = tr("Abre el juego para empezar.", "Open the game to start.")
        val STAR = Sprite("...a...", "...a...", "aaaaaaa", ".aaaaa.", "..aaa..", ".aa.aa.", ".a...a.")
    }
}
