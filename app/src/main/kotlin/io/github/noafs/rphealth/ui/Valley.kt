package io.github.noafs.rphealth.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.tr
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lo que se ve del poblado. El valle se vuelve a dibujar solo si cambia algo de esto. */
private data class Look(
    val hero: String,
    val known: Set<String>,
    val levels: Map<String, Int>,
    val inWorks: Set<String>,
    /** Quién hay en cada edificio, y cuánta gente vive aquí. */
    val workers: Map<String, String>,
    val people: Int,
)

/** Dónde pisa cada edificio, en píxeles del valle, y por dónde va su camino hasta la plaza. */
private class Spot(val x: Int, val y: Int, vararg val road: Pair<Int, Int>)

private val spots = mapOf(
    "mina" to Spot(20, 50, 30 to 62, 56 to 88),
    "atalaya" to Spot(52, 45, 56 to 62),
    "torre" to Spot(79, 43, 60 to 60),
    "aserradero" to Spot(105, 56, 94 to 84),
    "ermita" to Spot(17, 81, 28 to 92),
    "fragua" to Spot(42, 78, 44 to 92),
    "botica" to Spot(72, 77, 70 to 92),
    "posada" to Spot(24, 109),
    "altar" to Spot(56, 107),
    "joyeria" to Spot(92, 103),
    "sastreria" to Spot(27, 137, 42 to 120),
    "peleteria" to Spot(53, 139),
    "flecheria" to Spot(79, 134, 68 to 122),
    "huerto" to Spot(20, 168, 38 to 150, 42 to 120),
    "establo" to Spot(53, 170, 40 to 150, 42 to 120),
    "embarcadero" to Spot(98, 160, 88 to 142, 68 to 122),
)

private val plaza = 56 to 110

/** Una casa por cada persona que vive en el poblado, por orden de llegada. */
private val homes = listOf(40 to 62, 108 to 112, 8 to 122, 92 to 82, 8 to 95, 78 to 58, 66 to 152, 10 to 148, 108 to 82, 36 to 153, 98 to 127, 71 to 169, 100 to 188)

private const val WIDTH = 128
private const val HEIGHT = 190

private val house = Sprite("....tu......", "...kttk.....", "..kttttkkk..", ".kttttttttk.", "kkkkkkkkkkkk", ".kppppppqqk.", ".kpyypkkqqk.", ".kpyypktqqk.", ".kkkkkkkkkk.")
private val tree = Sprite("...kkk...", "..kgggk..", ".kggggghk", "kgggggghk", "kggggghhk", ".kgghhhk.", "..kkukk..", "...kuk...")
private val pine = Sprite("....k....", "...kgk...", "..kgghk..", "..kghhk..", ".kggghhk.", ".kgghhhk.", "kgggghhhk", "kkkkukkkk", "...kuk...")
private val rock = Sprite("..kkkk..", ".kmmnnk.", "kmmnnnnk", "kkkkkkkk")

private const val INK = 0xFF0C0C18
private const val WOOD = 0xFFA86020
private const val DARK_WOOD = 0xFF603008
private const val SKIN = 0xFFF8C090
private const val WATER = 0xFF3088D8
private const val SHORE = 0xFFD8C080
private const val GOLD = 0xFFF8B800

/** Un lienzo de [width] por [height] píxeles con el valle en el centro. */
private class Painter(val width: Int, val height: Int) {
    private val pixels = IntArray(width * height)
    private val left = (width - WIDTH) / 2
    /** Los bordes, en las medidas del valle. */
    val west = -left
    val east = width - left

    fun rect(color: Long, x: Int, y: Int, w: Int = 1, h: Int = 1) = fill(color.toInt(), x, y, w, h)

    private fun fill(color: Int, x: Int, y: Int, w: Int, h: Int) {
        val from = max(0, x + left)
        val to = min(width, x + left + w)
        if (from < to) for (row in max(0, y) until min(height, y + h)) pixels.fill(color, row * width + from, row * width + to)
    }

    /** Oscurece lo que hay debajo. */
    fun shade(x: Int, y: Int, w: Int, h: Int) {
        for (row in y until min(height, y + h)) for (column in max(0, x + left) until min(width, x + left + w)) {
            val c = pixels[row * width + column]
            pixels[row * width + column] = (c and 0xFF000000.toInt()) or ((c shr 16 and 255) * 4 / 5 shl 16) or ((c shr 8 and 255) * 4 / 5 shl 8) or ((c and 255) * 4 / 5)
        }
    }

    /** [x] es el centro e [y] donde pisa. */
    fun sprite(s: Sprite, tint: Tint, x: Int, y: Int) {
        for ((j, row) in s.rows.withIndex()) for ((i, ch) in row.withIndex()) tint.of(ch)?.let { fill(it.toArgb(), x - s.width / 2 + i, y - s.height + j, 1, 1) }
    }

    fun oval(color: Long, cx: Int, cy: Int, rx: Int, ry: Int) = oval(cx, cy, rx, ry) { _, _ -> color }
    fun oval(cx: Int, cy: Int, rx: Int, ry: Int, color: (Int, Int) -> Long) {
        for (y in -ry..ry) for (x in -rx..rx) if (x * x * ry * ry + y * y * rx * rx <= rx * rx * ry * ry) rect(color(cx + x, cy + y), cx + x, cy + y)
    }

    /** Un camino o un río, con su orilla. */
    fun line(points: List<Pair<Int, Int>>, wide: Int, color: Long, edge: Long) {
        for (rim in listOf(1, 0)) for ((a, b) in points.zipWithNext()) {
            val n = max(1, max(abs(b.first - a.first), abs(b.second - a.second)))
            for (i in 0..n) {
                val x = a.first + (b.first - a.first) * i / n.toFloat() - wide / 2f - rim
                val y = a.second + (b.second - a.second) * i / n.toFloat() - wide / 2f - rim
                rect(if (rim == 1) edge else color, x.roundToInt(), y.roundToInt(), wide + 2 * rim, wide + 2 * rim)
            }
        }
    }

    fun image(): ImageBitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Siempre el mismo número entre 0 y 1 para el mismo [n]. */
private fun speck(n: Int): Float = (sin(n * 127.1) * 43758.5453).let { (it - floor(it)).toFloat() }

private fun Painter.land() {
    listOf(0xFF4E8AA6, 0xFF62A3C4, 0xFF78C8F0, 0xFF93D3F3).forEachIndexed { i, c -> rect(c, west, i * 26 / 4, width, 8) }
    for (layer in 0..1) for (x in west until east) {
        val t = x / 128f * 6.28f
        val h = (26 * (0.75f - layer * 0.25f) * (0.55f + 0.3f * sin(t * (1.3f + layer) + 3) + 0.15f * sin(t * (3.1f + layer) + 6))).roundToInt()
        rect(if (layer == 1) 0xFF5FB27A else 0xFF6CBCB0, x, 26 - h, 1, h + 1)
    }
    rect(0xFF58A840, west, 26, width, height - 26)
    rect(0xFF76B663, west, 26, width, 1)
    for (i in 0 until width) {
        val x = west + (speck(i + 5) * width).toInt()
        val y = 29 + (speck(i + 104) * (height - 30)).toInt()
        rect(if (i % 5 == 0) 0xFF8CC850 else 0xFF488A34, x, y, 1 + i % 3)
        if (i % 9 == 0) { rect(0xFFF8F8F8, x, y); rect(GOLD, x + 1, y) }
    }
    for (y in 0 until 34) {
        val half = 6 + (y * 0.9f).toInt()
        rect(if (y < 6) 0xFFF8F8F8 else if (y % 7 == 3) 0xFF5F6880 else 0xFF707890, 20 - half, 14 + y, 2 * half)
        rect(if (y < 6) 0xFFB8C0D8 else 0xFF4C546C, 20 + (half * 0.35f).toInt(), 14 + y, (half * 0.65f).toInt())
    }
    line(listOf(127 to 30, 122 to 50, 125 to 72, 116 to 92, 121 to 116, 114 to 138, 107 to 152), 6, WATER, SHORE)
    oval(SHORE, 104, 160, 25, 16)
    oval(WATER, 104, 160, 23, 14)
    for (i in 0 until 12) rect(0xFF78C0F0, 88 + (speck(i) * 30).toInt(), 150 + (speck(i + 40) * 18).toInt(), 3)
}

private fun Painter.building(id: String, at: Spot, look: Look) {
    val (x, y) = at.x to at.y
    val art = buildingSprites[id] ?: return
    val tint = buildingTints[id] ?: plainTint
    val level = look.levels[id] ?: 0
    when {
        // Lo que aún no se ha descubierto es monte, bosque o agua, no un hueco.
        id !in look.known -> when (id) {
            "embarcadero" -> Unit
            "mina" -> sprite(rock, plainTint, x, y)
            else -> { sprite(if (id == "aserradero") pine else tree, plainTint, x - 4, y); sprite(tree, plainTint, x + 5, y + 1) }
        }
        level == 0 && id !in look.inWorks -> {
            rect(0xFFA07848, x - 8, y - 5, 16, 5)
            rect(0xFF805830, x - 8, y - 1, 16)
            for (k in 0..3) rect(DARK_WOOD, x - 8 + k * 5, y - 8, 1, 8)
            rect(WOOD, x - 8, y - 6, 16)
        }
        else -> {
            shade(x - 7, y, 16, 2)
            // Lo que se está empezando solo tiene en pie la mitad de abajo.
            sprite(if (level > 0) art else art.lower(art.height / 2), tint, x, y)
            if (level > 3) for ((dx, c) in listOf(-10 to 0xFFF87858, 8 to GOLD)) { rect(0xFF187828, x + dx, y - 2, 2, 2); rect(c, x + dx, y - 3) }
            if (level > 7) { rect(DARK_WOOD, x + 9, y - 13, 1, 11); rect(0xFFD83020, x + 10, y - 13, 3, 3) }
            if (id in look.inWorks) sprite(scaffold, plainTint, x, y)
        }
    }
}

private fun Painter.person(x: Int, y: Int, tint: Tint) {
    val (a, b) = tint.a.toLong() to tint.b.toLong()
    rect(INK, x - 1, y - 7, 5, 8)
    rect(SKIN, x, y - 6, 3, 2)
    rect(b, x, y - 7, 3)
    rect(a, x, y - 4, 3, 3)
    rect(b, x, y - 1)
    rect(b, x + 2, y - 1)
}

private fun Color.toLong() = toArgb().toLong()

private fun Painter.hero(x: Int, y: Int, tint: Tint) {
    val (a, b, c) = Triple(tint.a.toLong(), tint.b.toLong(), tint.c.toLong())
    rect(INK, x - 1, y - 9, 6, 10)
    rect(a, x, y - 8, 4, 2)
    rect(SKIN, x + 1, y - 6, 3, 2)
    rect(a, x, y - 4, 4, 3)
    rect(c, x + 1, y - 3, 2)
    rect(b, x, y - 1)
    rect(b, x + 3, y - 1)
    rect(0xFFB8C0D8, x + 5, y - 8, 1, 6)
}

private fun paint(look: Look, width: Int): ImageBitmap = Painter(width, HEIGHT).apply {
    land()
    fun stands(id: String) = id in look.known && ((look.levels[id] ?: 0) > 0 || id in look.inWorks)
    for ((id, at) in spots) if (stands(id)) line(listOf(at.x to at.y + 1) + at.road + plaza, 3, 0xFFD8B070, 0xFFB08848)
    oval(plaza.first, plaza.second, 17, 8) { x, y -> if ((x + y) % 4 == 0) 0xFFA8A090 else 0xFFC8C0B0 }
    if (stands("huerto")) for (i in 0..3) {
        rect(0xFF805830, 4, 173 + i * 4, 30, 2)
        for (x in 5 until 33 step 3) rect(if (i % 2 == 1) GOLD else 0xFF48B030, x, 172 + i * 4, 1, 2)
    }
    if (stands("establo")) {
        for (x in 42 until 72 step 5) rect(DARK_WOOD, x, 180, 1, 5)
        rect(WOOD, 42, 181, 30)
        for ((x, y) in listOf(47 to 178, 60 to 177)) { rect(0xFFF8F8F8, x, y - 3, 5, 3); rect(INK, x + 5, y - 3, 2, 2); rect(INK, x, y); rect(INK, x + 4, y) }
    }
    // De lejos a cerca, para que lo de delante tape lo de detrás.
    val things = mutableListOf<Pair<Int, () -> Unit>>()
    for ((id, at) in spots) things += at.y to { building(id, at, look) }
    for ((x, y) in homes.take(look.people)) things += y to { sprite(house, plainTint, x, y) }
    for ((x, y) in listOf(86 to 66, 121 to 48, 92 to 55, 118 to 68)) things += y to { sprite(pine, plainTint, x, y) }
    for ((x, y) in listOf(4 to 66, 8 to 134, 120 to 184, 84 to 187, 4 to 108)) things += y to { sprite(tree, plainTint, x, y) }
    // En una pantalla ancha, a los lados hay más bosque.
    for (i in 0 until (width - WIDTH) / 3) {
        val x = if (i % 2 == 0) west + (speck(i) * -west).toInt() else WIDTH + 6 + (speck(i) * (east - WIDTH - 6)).toInt()
        val y = 52 + (speck(i + 60) * 136).toInt()
        things += y to { sprite(if (i % 3 == 0) pine else tree, plainTint, x, y) }
    }
    things += 48 to { sprite(rock, plainTint, 38, 48) }
    look.workers.entries.forEachIndexed { i, (id, who) ->
        val at = spots[id] ?: return@forEachIndexed
        val tint = neighborSprites[who]?.second ?: return@forEachIndexed
        things += at.y + 3 to { person(at.x + if (i % 2 == 1) -12 else 9, at.y + 3, tint) }
    }
    things += 117 to { hero(62, 117, heroTints[look.hero] ?: heroTints.values.first()) }
    things.sortedBy { it.first }.forEach { it.second() }
}.image()

/** El edificio que se quería tocar en ([x], [y]), en píxeles del valle. */
private fun touched(known: Set<String>, x: Float, y: Float): String? =
    spots.filter { (id, at) -> id in known && abs(x - at.x) <= 11 && y in at.y - 19f..at.y + 5f }.minByOrNull { (_, at) -> hypot(x - at.x, y - (at.y - 7)) }?.key

/**
 * El poblado, en un valle: cada edificio está donde tiene sentido y al tocarlo se llama a [open]. El que se está haciendo lleva
 * andamio, y el que se termina lo conserva hasta el día siguiente a [today].
 */
@Composable
fun VillageScene(engine: Engine, s: GameState, today: String, modifier: Modifier = Modifier, open: (String) -> Unit) {
    val content = engine.content
    val seen = s.village.levelsSeen(today)
    val next = engine.nextBuilding(s)?.id
    val look = Look(
        s.heroId,
        content.buildings.filter { engine.trades.canBuild(s, it) }.map { it.id }.toSet(),
        seen,
        content.buildings.filter { it.id == next && s.village.growth > 0 || (s.village.levels[it.id] ?: 0) > (seen[it.id] ?: 0) }.map { it.id }.toSet(),
        engine.trades.workers(s).entries.associate { (b, n) -> b.id to n.id }.filterKeys { (seen[it] ?: 0) > 0 },
        s.neighbors.size,
    )
    fun names(ids: (String) -> Boolean) = content.buildings.filter { ids(it.id) }.joinToString { it.name.lowercase() }
    val built = names { (seen[it] ?: 0) > 0 }
    val works = names { it in look.inWorks }
    val description = listOfNotNull(
        if (built.isEmpty()) tr("Un valle vacío", "An empty valley") else tr("Poblado con ", "Village with ") + built,
        if (works.isEmpty()) null else tr("En obras: ", "Being built: ") + works,
    ).joinToString(". ")
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        // Píxeles enteros, para que todos midan lo mismo. En pantallas anchas no crecen sin fin: se ve más campo.
        val pixel = with(density) { min(floor(maxWidth.toPx() / WIDTH), floor(4.dp.toPx())) }.coerceAtLeast(1f)
        val columns = with(density) { ceil(maxWidth.toPx() / pixel).toInt() }
        val image = remember(look, columns) { paint(look, columns) }
        val known by rememberUpdatedState(look.known)
        val tap by rememberUpdatedState(LocalTap.current)
        val go by rememberUpdatedState(open)
        Canvas(
            Modifier.fillMaxWidth().height(with(density) { (HEIGHT * pixel).toDp() }).inked().semantics { contentDescription = description }
                .pointerInput(pixel, columns) { detectTapGestures { at -> touched(known, at.x / pixel - (columns - WIDTH) / 2, at.y / pixel)?.let { tap(); go(it) } } },
        ) {
            drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset.Zero, IntSize((columns * pixel).toInt(), (HEIGHT * pixel).toInt()), filterQuality = FilterQuality.None)
        }
    }
}
