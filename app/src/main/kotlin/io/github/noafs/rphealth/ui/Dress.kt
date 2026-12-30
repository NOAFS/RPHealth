package io.github.noafs.rphealth.ui

/** Dónde se lleva lo que se ve de un talento. De cada sitio solo se dibuja una cosa. */
private enum class Place { HEAD, HALO, FACE, SHOULDERS, HAND, WEAPON, BACK, BELT, ARMS, FEET, AROUND, RANKS, HAWK, FLAME }

/**
 * Por dónde va cada cosa en el dibujo de un héroe: la cara de [left] a [right], con los ojos en [eyes] y la barbilla en [chin]; los
 * hombros en [shoulder], el cuerpo de [from] a [to] y el cinturón en [belt]. [off] es la mano libre, [hand], la del arma, y [blade],
 * lo que brilla de ella. [hat] es la última fila de lo que lleva en la cabeza a los lados.
 */
private class Frame(
    val left: Int, val right: Int, val eyes: Int, val chin: Int, val shoulder: Int, val from: Int, val to: Int, val belt: Int,
    val off: Pair<Int, Int>, val hand: Pair<Int, Int>, val blade: List<Pair<IntRange, IntRange>>, val shines: String = "mwn", val hat: Int = 0,
) {
    val middle get() = (left + right) / 2
}

private val frames = mapOf(
    "filo" to Frame(4, 12, 8, 12, 14, 1, 14, 18, 2 to 18, 15 to 17, listOf(16..17 to 0..14), shines = "w", hat = 7),
    "egida" to Frame(4, 12, 6, 10, 12, 2, 15, 18, 3 to 15, 18 to 14, listOf(16..19 to 1..8)),
    "yunque" to Frame(5, 11, 5, 9, 12, 1, 15, 17, 1 to 15, 18 to 13, listOf(15..19 to 0..4)),
    "tejo" to Frame(6, 12, 6, 9, 11, 5, 13, 15, 3 to 15, 16 to 12, listOf(15..16 to 2..21), shines = "w"),
    "zarza" to Frame(6, 11, 7, 10, 13, 2, 14, 17, 2 to 16, 17 to 15, listOf(16..19 to 9..13, 0..3 to 19..22)),
    "rocio" to Frame(4, 14, 7, 10, 12, 2, 17, 17, 3 to 16, 16 to 16, emptyList()),
    "bellota" to Frame(6, 13, 8, 11, 13, 2, 15, 16, 3 to 16, 17 to 16, listOf(18..19 to 3..11), shines = "13", hat = 11),
    "tinta" to Frame(5, 13, 10, 14, 16, 3, 16, 18, 3 to 19, 17 to 19, listOf(6..14 to 19..21), shines = "n", hat = 10),
    "osario" to Frame(5, 14, 8, 10, 13, 4, 14, 17, 3 to 19, 15 to 17, listOf(15..18 to 18..22)),
)

/** Un dibujo que se puede salir por los lados. */
private class Board(rows: Array<out String>) {
    private val cells = HashMap<Pair<Int, Int>, Char>()
    init { rows.forEachIndexed { y, row -> row.forEachIndexed { x, ch -> if (ch != '.') cells[x to y] = ch } } }

    operator fun get(x: Int, y: Int): Char = cells[x to y] ?: '.'
    operator fun set(x: Int, y: Int, ch: Char) { if (ch == '.') cells.remove(x to y) else cells[x to y] = ch }

    fun put(art: Sprite, x: Int, y: Int, isBehind: Boolean = false) = art.rows.forEachIndexed { dy, row ->
        row.forEachIndexed { dx, ch -> if (ch != '.' && (!isBehind || this[x + dx, y + dy] == '.')) this[x + dx, y + dy] = ch }
    }

    /** Cambia el color de lo que ya está dibujado, sin tocar el contorno. */
    fun paint(xs: IntRange, ys: IntRange, only: String? = null, ink: (Int, Int) -> Char?) {
        for (y in ys) for (x in xs) { val old = this[x, y]; if (old != '.' && (if (only != null) old in only else old != 'k')) ink(x, y)?.let { this[x, y] = it } }
    }

    fun top(xs: IntRange) = cells.keys.filter { it.first in xs }.minOf { it.second }

    fun dressed(): Dressed {
        val left = minOf(0, cells.keys.minOf { it.first })
        val top = minOf(0, cells.keys.minOf { it.second })
        val right = maxOf(WIDE - 1, cells.keys.maxOf { it.first })
        return Dressed(Sprite(*Array(TALL - top) { y -> String(CharArray(right - left + 1) { x -> this[x + left, y + top] }) }), -left)
    }

    private companion object {
        const val WIDE = 20
        const val TALL = 24
    }
}

/** El héroe con lo que lleva. El dibujo de siempre empieza [left] columnas más adentro. */
class Dressed(val sprite: Sprite, val left: Int) {
    private val steps by lazy { listOf(true, false).map { sprite.lift(it, left + 10) } }

    fun stepping(isLeft: Boolean) = steps[if (isLeft) 0 else 1]
}

private val horns = Sprite("w...........w", "ww.........ww", "kpk.kkkkk.kpk", ".kpkmmmmmkpk.", "..kmmwmmmnk..", "..kmmmmmmnk..", ".kyyyyyyyyyk.")
private val hood = Sprite("....kkkkk....", "..kkgggghkk..", ".kggggggghhk.", ".kggggggghhk.", "kgghhhhhhhghk")
private val halo = Sprite("..yyyyyyy..", ".y.......y.", "..yyyyyyy..")
private val sailDagger = Sprite("..k..", ".kwk.", ".kmk.", ".kmk.", ".kmk.", "yyyyy", "kyyyk", ".ksk.", "..k..")
private val tallShield = Sprite("kkkkkkkk", "kmmmmmnk", "kmaaaabk", "kmaccabk", "kmccccbk", "kmaccabk", "kmaaaabk", "kmaaaabk", "kmaaaabk", ".kmaabk.", "..kmbk..", "...kk...")
private val sickle = Sprite("..kkkk..", ".kyyyyk.", "kyykkyyk", "kyk..kyk", ".k..kyyk", "...kyyk.", "...ktk..", "...ktk..", "...kkk..")
private val bigQuiver = Sprite("r.w.r.w", "r.w.r.w", "t.t.t.t", "kkkkkkk", "kuqquqk", "kuttuuk", ".kuttuk", ".kuttuk", "..kkkk.")
private val banner = Sprite(
    "ky........", "kkkkkkkkkk", "ktaaaaaaab", "ktaaacaaab", "ktaacccaab", "ktaaacaaab", "ktaaaaaab.", "ktbbbbb...", "kt........",
    *Array(20) { "kt" },
)
private val hawk = Sprite("....kkk..", "...kttuk.", "k..kwkyyk", "kukkttkk.", "kuttppk..", ".kutppk..", "..kkkk...", "...yy....")
private val flame = Sprite("..e..", ".e...", ".ee.e", "eeee.", "eeeee", "ewwee", ".wwe.")
private val page = Sprite("wwww", "wnnw", "wwww", "wnww", "wwww")
private val shade = Sprite("..kkkk..", ".kzzzzk.", "kzzzzzzk", "kzvzzvzk", "kzzzzzzk", ".kzzzzk.", "kzzzzzzk", "kzzzzzzk", "kzzzzzzk", "kzkzzkzk")
private val wind = Sprite("...eee.....", "..e...e.eee", "eeeeeee....", "....eeeeeee")
private val loops = Sprite(".yyy.", "y...y", "y...y", ".yyy.")

/** Una capa por detrás, que se abre hacia abajo, y su cuello por delante. */
private fun cape(b: Board, f: Frame, bottom: Int, ragged: Boolean, ink: (Int, Int) -> Char) {
    for (y in f.shoulder..bottom) {
        val wide = (y - f.shoulder) / 4 + 1
        val from = f.from - wide
        val to = f.to + wide - 1
        for (x in from..to) if (b[x, y] == '.' && !(ragged && y > bottom - 3 && (x * 7 + y * 3) % 5 < 2)) b[x, y] = if (x == from || x == to || y == bottom || y == f.shoulder) 'k' else ink(x, y)
    }
    b.paint(f.from + 1..f.to - 1, f.shoulder - 1..f.shoulder + 1) { x, y -> if (y == f.shoulder + 1 && (x - f.middle) in -2..2) null else ink(x, y) }
}

private class Garment(val place: Place, val wear: Board.(Frame) -> Unit)

private fun Board.bareHead(f: Frame) {
    fun isBlade(x: Int, y: Int) = f.blade.any { (xs, ys) -> x in xs.first - 1..xs.last && y in ys }
    for (y in -2..f.eyes - 2) for (x in 0..19) if (!isBlade(x, y) && (y <= f.hat || x in f.left - 2..f.right + 2)) this[x, y] = '.'
    for (y in f.eyes - 1..f.hat) for (x in 0..19) if (!isBlade(x, y) && x !in f.left - 1..f.right + 1) this[x, y] = '.'
}

private fun Board.blade(f: Frame, ink: Char, spark: Char) {
    if (f.blade.isEmpty()) return listOf(f.off, f.hand).forEach { (x, y) ->
        paint(x - 2..x + 2, y..y + 1, "w") { px, _ -> if (px % 2 == 0) spark else ink }
        for ((dx, dy) in listOf(0 to -2, 2 to -1, -2 to 0, 1 to 3, -1 to 3)) if (this[x + dx, y + dy] == '.') this[x + dx, y + dy] = ink
    }
    for ((xs, ys) in f.blade) {
        paint(xs, ys, f.shines) { x, y -> if ((x + y) % 4 == 0) spark else ink }
        for (y in ys) for (x in xs) if (this[x, y] == '.' && (x * 5 + y * 3) % 11 == 0) this[x, y] = ink
    }
}

private val garments: Map<String, Garment> = mapOf(
    "barbaro-1" to Garment(Place.HEAD) { f -> bareHead(f); put(horns, f.middle - 6, f.eyes - 8) },
    "barbaro-3" to Garment(Place.FACE) { f ->
        for (i in -1..3) this[f.right - 2 + (i + 1) / 3, f.eyes + i] = 'r'
        this[f.left + 1, f.eyes + 2] = 'r'; this[f.left + 2, f.eyes + 3] = 'r'
    },
    "barbaro-7" to Garment(Place.SHOULDERS) { f -> cape(this, f, 19, true) { x, y -> if ((x * 3 + y * 5) % 7 < 2) 'u' else 't' } },
    "duelista-1" to Garment(Place.HAND) { f -> put(sailDagger, f.off.first - 2, f.off.second - 7) },
    "duelista-2" to Garment(Place.SHOULDERS) { f -> cape(this, f, 21, false) { x, y -> if ((x + y / 3) % 4 == 0) 'k' else 'j' } },
    "duelista-8" to Garment(Place.WEAPON) { f -> put(loops, f.hand.first - 2, f.hand.second - 2); this[f.hand.first, f.hand.second - 3] = 'y'; this[f.hand.first, f.hand.second + 2] = 'w' },
    "paladin-1" to Garment(Place.HAND) { f -> put(tallShield, f.off.first - 4, f.off.second - 5) },
    "paladin-7" to Garment(Place.BACK) { f -> put(banner, f.left - 5, -5, isBehind = true) },
    "paladin-9" to Garment(Place.HALO) { f -> put(halo, f.middle - 5, top(f.left..f.right) - 4) },
    "arquero-1" to Garment(Place.BACK) { f -> put(bigQuiver, f.from - 4, f.shoulder - 8) },
    "arquero-7" to Garment(Place.HAWK) { f -> put(hawk, f.from - 7, f.shoulder - 7) },
    "arquero-8" to Garment(Place.HEAD) { f ->
        bareHead(f)
        put(hood, f.middle - 6, f.eyes - 6)
        for (y in f.eyes - 1..f.chin + 1) { put(Sprite("kgh"), f.middle - 6, y); put(Sprite("hhk"), f.middle + 4, y) }
    },
    "picaro-6" to Garment(Place.WEAPON) { f -> blade(f, 'f', 'g') },
    "picaro-7" to Garment(Place.FACE) { f -> for (y in f.eyes + 2..f.chin) for (x in f.left..f.right) if (this[x, y] != '.' && x - f.left >= y - f.chin + 1 && f.right - x >= y - f.chin + 1) this[x, y] = 'j' },
    "picaro-8" to Garment(Place.BELT) { f ->
        paint(f.from + 2..f.to - 2, f.belt..f.belt) { x, _ -> if (x % 3 == 0) 'y' else 'u' }
        paint(f.from + 2..f.to - 2, f.belt + 1..f.belt + 2) { x, _ -> if (x % 3 == 0) 'w' else null }
    },
    "monje-1" to Garment(Place.AROUND) { _ ->
        for (y in -3..23) {
            val half = when { y < 0 -> 5 + (y + 3) * 2; y < 16 -> 11 + y / 8; else -> 13 + (y - 16) / 3 }
            for (x in listOf(9 - half, 10 + half)) { if (this[x, y] == '.') this[x, y] = 'y'; if (y % 3 == 0 && this[x + if (x < 9) 1 else -1, y] == '.') this[x + if (x < 9) 1 else -1, y] = 'p' }
            if (y == -3 || y == 23) for (x in 9 - half..10 + half) if (this[x, y] == '.') this[x, y] = 'y'
        }
    },
    "monje-2" to Garment(Place.ARMS) { f -> for ((x, y) in listOf(f.off, f.hand)) for (r in listOf(-3, -1)) paint(x - 2..x + 2, y + r..y + r) { px, _ -> if (px % 2 == 0) 'm' else 'n' } },
    "monje-3" to Garment(Place.FEET) { f -> put(wind, f.from - 5, 20, isBehind = true); put(wind, f.to - 3, 20, isBehind = true) },
    "umbrio-4" to Garment(Place.SHOULDERS) { f -> cape(this, f, 23, true) { x, y -> if ((x * 5 + y) % 6 == 0) 'v' else 'z' } },
    "umbrio-7" to Garment(Place.RANKS) { f -> put(shade, f.from - 6, 10, isBehind = true); put(shade, f.to, 7, isBehind = true) },
    "umbrio-8" to Garment(Place.WEAPON) { f -> blade(f, 'v', 'w') },
    "druida-1" to Garment(Place.SHOULDERS) { f -> cape(this, f, 23, false) { x, y -> if (y == 22) '6' else if ((x * 3 + y * 2) % 7 < 2) 'u' else if (y % 5 == 0) '5' else '4' } },
    "druida-2" to Garment(Place.HAND) { f -> put(sickle, f.off.first - 4, f.off.second - 7) },
    "druida-3" to Garment(Place.FACE) { f ->
        for (x in listOf(f.left + 1, f.right - 1)) { this[x, f.eyes + 2] = 'i'; this[x + if (x < f.middle) 1 else -1, f.eyes + 3] = 'i' }
        this[f.middle, f.eyes - 1] = 'i'; this[f.middle, f.eyes] = 'i'
        for ((x, y) in listOf(f.off, f.hand)) paint(x - 1..x + 1, y - 2..y - 2) { _, _ -> 'i' }
    },
    "arcanista-1" to Garment(Place.ARMS) { f -> for ((x, y) in listOf(f.off, f.hand)) {
        fun ink(px: Int, py: Int) = if ((px + py) % 2 == 0) 'i' else 'e'
        // Con guantes no hay piel que pintar: los signos salen encima.
        val isBare = (x - 2..x + 2).any { px -> (y - 1..y + 1).any { py -> this[px, py] in "sd" } }
        if (isBare) paint(x - 2..x + 2, y - 1..y + 1, "sd", ::ink) else paint(x - 1..x + 1, y..y, ink = ::ink)
    } },
    "arcanista-3" to Garment(Place.AROUND) { _ -> put(page, -5, 4); put(page, -3, 14); put(page, 21, 9); put(page, 20, 18) },
    "arcanista-4" to Garment(Place.FLAME) { f -> put(flame, f.to + 4, f.shoulder - 12) },
)

/** Los talentos que tienen dibujo. */
val garmentIds: Set<String> get() = garments.keys

/** El dibujo de [heroId] con lo que se ve de sus talentos. De los que van en el mismo sitio, el primero de [seen]. */
fun dressed(heroId: String, seen: List<String>): Dressed {
    val id = if (heroId in frames) heroId else frames.keys.first()
    val worn = seen.mapNotNull(garments::get).distinctBy { it.place }.sortedBy { ORDER.indexOf(it.place) }
    val board = Board(heroSprites.getValue(id).rows)
    worn.forEach { it.wear(board, frames.getValue(id)) }
    return board.dressed()
}

/** Primero lo que va pegado al cuerpo; lo que flota, al final. */
private val ORDER = listOf(
    Place.FACE, Place.ARMS, Place.BELT, Place.WEAPON, Place.SHOULDERS, Place.HEAD, Place.HALO, Place.BACK, Place.HAND, Place.HAWK, Place.FEET, Place.RANKS, Place.FLAME, Place.AROUND,
)
