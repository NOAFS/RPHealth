package io.github.noafs.andanza.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.noafs.andanza.core.Slot
import kotlin.math.ceil
import kotlin.math.floor

/** Dibujos propios en píxeles. Cada letra es un color; el punto es transparente. */
class Sprite(vararg val rows: String) {
    val width = rows.maxOf { it.length }
    val height = rows.size
}

private val base = mapOf(
    'k' to Color(0xFF0C0C18), 'w' to Color(0xFFF8F8F8), 's' to Color(0xFFF8C090), 'm' to Color(0xFFB8C0D8),
    'n' to Color(0xFF707890), 't' to Color(0xFFA86020), 'u' to Color(0xFF603008), 'y' to Color(0xFFF8B800),
    'o' to Color(0xFFF87830), 'r' to Color(0xFFD83020), 'g' to Color(0xFF48B030), 'h' to Color(0xFF187828),
    'd' to Color(0xFFD88858), 'p' to Color(0xFFF0D8A8), 'q' to Color(0xFFC09858),
)

/** Colores a (principal), b (sombra) y c (detalle). */
data class Tint(val a: Color, val b: Color, val c: Color) {
    fun of(ch: Char): Color? = when (ch) { 'a' -> a; 'b' -> b; 'c' -> c; else -> base[ch] }
}

val monsterTints = listOf(
    Tint(Color(0xFF68C030), Color(0xFF307818), Color(0xFFD8F878)),
    Tint(Color(0xFF7868E0), Color(0xFF403898), Color(0xFFC8B8F8)),
    Tint(Color(0xFFD87838), Color(0xFF904010), Color(0xFFF8C888)),
    Tint(Color(0xFFD83050), Color(0xFF881830), Color(0xFFF8A890)),
)

fun DrawScope.sprite(s: Sprite, tint: Tint, topLeft: Offset, pixel: Float, flip: Boolean = false, alpha: Float = 1f) {
    s.rows.forEachIndexed { y, row ->
        var x = 0
        while (x < row.length) {
            val ch = row[x]
            var end = x + 1
            while (end < row.length && row[end] == ch) end++
            tint.of(ch)?.let { color ->
                val from = if (flip) s.width - end else x
                // Se redondea a píxeles enteros para que no aparezcan rendijas.
                val left = floor(topLeft.x + from * pixel)
                val top = floor(topLeft.y + y * pixel)
                val right = ceil(topLeft.x + (from + end - x) * pixel)
                val bottom = ceil(topLeft.y + (y + 1) * pixel)
                drawRect(color, Offset(left, top), Size(right - left, bottom - top), alpha)
            }
            x = end
        }
    }
}

@Composable
fun SpriteImage(s: Sprite, tint: Tint, modifier: Modifier = Modifier) {
    Canvas(modifier.clearAndSetSemantics {}) {
        val pixel = floor(minOf(size.width / s.width, size.height / s.height)).coerceAtLeast(1f)
        sprite(s, tint, Offset((size.width - s.width * pixel) / 2, size.height - s.height * pixel), pixel)
    }
}

/** Un héroe sobre un fondo más claro: en oscuro, el contorno negro se perdería. */
@Composable
fun Portrait(heroId: String, modifier: Modifier = Modifier) {
    Box(modifier.background(Palette.backdrop, pixelCorners).padding(4.dp)) {
        SpriteImage(heroSprites[heroId] ?: heroSprites.values.first(), heroTints[heroId] ?: heroTints.values.first(), Modifier.fillMaxSize())
    }
}

val heroTints = mapOf(
    "roble" to Tint(Color(0xFF38A848), Color(0xFF187030), Color(0xFFB8F078)),
    "zarza" to Tint(Color(0xFF9848C0), Color(0xFF602080), Color(0xFFF098F8)),
    "yunque" to Tint(Color(0xFFD84818), Color(0xFF902808), Color(0xFFF8B050)),
    "rocio" to Tint(Color(0xFF3098D8), Color(0xFF1860A0), Color(0xFFA8F0F8)),
    "bellota" to Tint(Color(0xFF88A828), Color(0xFF586810), Color(0xFFF8B848)),
    "tinta" to Tint(Color(0xFF3858E0), Color(0xFF203090), Color(0xFFF8C838)),
    "osario" to Tint(Color(0xFF585078), Color(0xFF302848), Color(0xFF78F8B0)),
    "trocha" to Tint(Color(0xFFC09238), Color(0xFF86621F), Color(0xFFF0D58A)),
)

/** Todos miden 20 por 24, con la cabeza grande para que se reconozcan también en pequeño. */
val heroSprites = mapOf(
    // Casco, escudo redondo y espada.
    "roble" to Sprite(
        ".......kkkkkk.......",
        ".....kkcaaaabkk.....",
        "....kcaaaaaaaabk....",
        "....kcaaaaaaaabk....",
        "...kmmmmmmmmmmmnk...",
        "...kmskkssskksnnk...",
        "...kmswkssswksnnk...",
        "...kmssssssssssnk...",
        "...knsssddddsssnk.k.",
        "....knssssssssnk.kmk",
        ".kkkkkkssssddkk..kmk",
        "kttttttkaaaaaabk.kmk",
        "ktccccctkaaaaaabkkmk",
        "ktcaaaactkaccaaabkmk",
        "ktcayyactkaaaaaakkmk",
        "ktcayyactkaaaaakyyyy",
        "ktcaaaactktttttkksk.",
        "kttccccttkyyttuk.tk.",
        ".kttttttkbaaaabk.kk.",
        "..kttttkkaabkaak....",
        "...kkkkkaabkkaak....",
        "......kttuk.kttuk...",
        "......kuuuk.kuuuk...",
        "......kkkkk.kkkkk...",
    ),
    // Melena y barba, y un hacha más alta que él.
    "yunque" to Sprite(
        ".....kkkkkkkk.kkkkk.",
        "....kooooooook.kmmmk",
        "...kocoooooook.kmwmk",
        "...kooooooooookkmwmk",
        "...kosssssssook.kmmk",
        "...koskkskksookkkkk.",
        "...koswksswsook.kuk.",
        "...kosssddssook.ktk.",
        "...kooosddsoook.ktk.",
        "...kocooooooook.ktk.",
        "...kooocooocook.ktk.",
        "..kkoooooooookkkktk.",
        ".kaabooocooookaabtk.",
        "kaaabbooooobbaaasssk",
        "kaaabkbooobkbaaasssk",
        "ksskkpppppppqkkkktk.",
        "kssskpppppppqk..ktk.",
        ".kkkkyyykkyyyk..ktk.",
        "...kttttttttuk..ktk.",
        "...kttttkktttuk.ktk.",
        "...ktttuk.kttuk.kkk.",
        "..kuuuuk..kuuuk.....",
        "..kuuuuuk.kuuuuk....",
        "..kkkkkkk.kkkkkk....",
    ),
    // Sombrero de ala ancha, mochila y arco.
    "trocha" to Sprite(
        ".......kkkkkkk......",
        "......kttttttuk.....",
        ".....kttttttttuk....",
        ".....kyyyyyyyyyk....",
        ".kkkkkttttttttukkkk.",
        "kttttttttttttttttuk.",
        ".kkuuuuuuuuuuuuukk..",
        "....ksskkskkssk.ktk.",
        "....ksswksswsskkwktk",
        "....kssssssssdk.w.kt",
        "....kksssddssk..w.kt",
        "..kkkkksssssk...w.kt",
        ".kttukaccccabk..w.kt",
        ".kttukaaccaaabkkw.kt",
        ".kttukaaaaaakabssytt",
        ".kttukaaaaaabkkssktt",
        ".kttukabaaaabk..w.kt",
        ".kuuukttyytttk..w.kt",
        "..kkkkaaabaaak..w.kt",
        "....kaaabkaaabk.wktk",
        "....kttuk.kttuk.ktk.",
        "....kttuk.kttuk..k..",
        "....kuuuuk.kuuuk....",
        "....kkkkkk.kkkkk....",
    ),
    // Capucha, pañuelo y dos cuchillos curvos.
    "zarza" to Sprite(
        ".......kkkkkk.......",
        ".....kkaaaaaakk.....",
        "....kcaaaaaaaabk....",
        "...kcaaaaaaaaaabk...",
        "...kcaaakkkkkaabk...",
        "...kaaakkkkkkkabk...",
        "...kaakwwkkkwwkbk...",
        "...kaakwykkkywkbk...",
        "...kaabkkkkkkkabk...",
        "...kaaabrrrrraabk...",
        "....kaaarrrrraak....",
        ".k..kkkrrrrrrrkk..k.",
        "kmk.kaabrrrbaaabk.km",
        "kmk.kaaabbbaaaabkkmk",
        "kmkkaakaaaaaakaakkmk",
        ".kmkaakacaacakaakmk.",
        ".kmksskaaaaaakssmk..",
        "..kysskkkkkkkkssyk..",
        "..kttkkkyykkkkttk...",
        "...kk.kbaabbabkk....",
        "......kaabkaabk.....",
        "......kuuk.kuuk.....",
        ".....kuuuk.kuuuk....",
        ".....kkkkk.kkkkk....",
    ),
    // Calva, ojos cerrados y barba larga.
    "rocio" to Sprite(
        ".......kkkkkk.......",
        ".....kksssssskk.....",
        "....kssssssssssk....",
        "....kswssssssssk....",
        "...kyyyyyyyyyyyyk...",
        "...kssssssssssssk...",
        "...ksskkksskkksdk...",
        "...ksssssssssssdk...",
        "....kssswwwwsssk....",
        "....kswwwwwwwwsk....",
        ".....kwwwwwwwwk.....",
        "....kkkwwwwwwkkk....",
        "...kaackwwwwkcaak...",
        "..kaaackwwwwkcaabk..",
        ".kaaaaacwwwwcaaaabk.",
        ".kaabkaaccccaakaabk.",
        ".ksskyyyyyyyyyyyssk.",
        ".kssskoaaaaaaboksssk",
        "..kkkkooaaaabookkkk.",
        ".....kaaacaaaabk....",
        ".....kaaacaaaabk....",
        "....kaaaacaaaaabk...",
        "....kkksskkksskkk...",
        "......kttk.kttk.....",
    ),
    // Cornamenta, corona de hojas y cayado.
    "bellota" to Sprite(
        ".kk.kk......kk.kk...",
        "ktkktk......ktkktk..",
        "ktttk........ktttk..",
        ".kktkkkkkkkkkktkk...",
        "...kktgggggggtkk.kk.",
        "...kggghhghhgggkkggk",
        "..kghgsssssssghgkggk",
        "..kgksskssksskgk.ktk",
        "..kgksskssksskgk.ktk",
        "...kgsssssssssgk.ktk",
        "...ktttsddstttk..ktk",
        "...kttttttttttk..ktk",
        "....kttttttttk...ktk",
        "...kaatttttttaak.ktk",
        "..kaaaatttttaaabkktk",
        "..kaaakatttakaaassk.",
        "..kabkaaatacakkkssk.",
        "..ksskaacaaaak..ktk.",
        "..kkkkttttcttk..ktk.",
        "....kaaaaaaaabk.ktk.",
        "....kacaaacaaabkktk.",
        "...kaaaaaaaaaabkktk.",
        "....kkuukkkuukk..kk.",
        "....kuuuk.kuuuk.....",
    ),
    // Sombrero de punta y un libro abierto.
    "tinta" to Sprite(
        "..........kkkk......",
        "........kkaaabk.....",
        ".......kaaaakkk.....",
        "......kaacaabk......",
        "......kaaaaabk......",
        ".....kaaaaacabk.....",
        ".....kaacaaaabk.....",
        "....kccccccccccck...",
        ".kkkkaaaaaaaaabkkkk.",
        "kaaaaaaaaaaaaaaaaabk",
        ".kkkksskkskkssdkkkk.",
        "....ksswksswssdk....",
        "....kwssssssssww....",
        "....kwwwssddwwwk....",
        ".....kwwwwwwwwk.....",
        "....kakwwwwwwkabk...",
        "...kaaakwwwwkaaabk..",
        "..kaaaakkwwkkaaaabk.",
        "..kaakkkkkkkkkkkaak.",
        "..ksskwwwwkwwwwkssk.",
        "..kssrwnnwkwnnwrssk.",
        "...kkrwwwwkwwwwrkk..",
        "....krrrrrkrrrrrk...",
        "....kbbbbbbbbbbbk...",
    ),
    // Calavera, túnica rota y guadaña.
    "osario" to Sprite(
        ".......kkkkk.kkkkkk.",
        ".....kkaaaaakmmmmmmk",
        "....kaaaaaaaakkkknmm",
        "...kaaaabbbaabktkknm",
        "...kaabwwwwwbabtk.km",
        "...kabwwwwwwwbktk.kk",
        "...kabwkkwkkwbktk...",
        "...kabwkckckwbktk...",
        "...kabwwwkwwwbktk...",
        "...kaabwwwwwbaktk...",
        "...kaabwkwkwbaktk...",
        "....kaabbbbbaaktk...",
        "...kaaaaaaaaakktk...",
        "..kaaakaccakaaktk...",
        "..kaaakaaaakaawwwk..",
        "..kaaakaccakkkwwwk..",
        "..kabkkaaaakb.ktk...",
        "..kwwkaaccaabkktk...",
        "..kwwkaaaaaabkktk...",
        "...kkaaaaaaaabktk...",
        "...kaaabaabaabktk...",
        "...kaabkaabkabktk...",
        "...kak.kak.kakkkk...",
        "....k...k...k.......",
    ),
)

val monsterSprites = mapOf(
    "slime" to Sprite(
        "................",
        "......kkkkk.....",
        "....kkaaaaakk...",
        "...kaccaaaaaak..",
        "..kaccaaaaaaabk.",
        "..kacaaaaaaaabk.",
        ".kaaakwaaakwabbk",
        ".kaaakkaaakkabbk",
        ".kaaaaaaaaaaabbk",
        ".kaaaakkkkkaabbk",
        ".kaaaaawkwaabbbk",
        "..kbaaaaaaabbbk.",
        "...kkkkkkkkkkk..",
    ),
    "bird" to Sprite(
        "..........kkkk..",
        ".kk......kaaaak.",
        ".kakk...kaaakwk.",
        ".kaaakk.kaaakkyy",
        "..kaaaakkaaaayyk",
        "..kabaaaaaaaaak.",
        "...kabbaaaacak..",
        "....kabbaaccak..",
        ".kkkkkabbaacak..",
        "kbbaabaabbaak...",
        ".kkkbbbaaaak....",
        "....kkkkkkk.....",
        "......y..y......",
        ".....yy.yy......",
    ),
    "plant" to Sprite(
        "....kk....kk....",
        "...kaak..kaak...",
        "...kacakkacak...",
        ".kk.kaaaaaak.kk.",
        "kaakkaaaaaakkaak",
        "kacaaakwakwaacak",
        ".kaaaakkakkaaak.",
        "..kbaaaaaaaabk..",
        "...kbwkwkwkbk...",
        "...kbkwkwkbbk...",
        "....kbbbbbbk....",
        ".....kttttk.....",
        "...kkttuttukk...",
        "..kttukttuktuk..",
        "..kkk.kkkk.kkk..",
    ),
    "golem" to Sprite(
        "....kkkkkkkk....",
        "...kcaaaaaabk...",
        "...kaaaaaaabk...",
        "...kayyaayybk...",
        "...kaakaakabk...",
        ".kkkaaaaaabbkkk.",
        "kcaakbbbbbbkcabk",
        "kaaakaaaacakaabk",
        "kaabkaacaaakaabk",
        "kabbkaaaaabkabbk",
        "kaabkabaabbkaabk",
        "kkkkkaaaabbkkkkk",
        "...kaabkkaabk...",
        "...kaabkkaabk...",
        "..kaaabkkaaabk..",
        "..kkkkkkkkkkkk..",
    ),
    "beast" to Sprite(
        "................",
        ".kk.kk..........",
        "kakkakk.......kk",
        "kaaaaaak.....kak",
        "kakwaaaak....kak",
        "kakkaaaaakkkkkak",
        "kaaaaaaaaaaaaabk",
        "kkcwkaaaaaaaabk.",
        ".kwkaaaaaaaaabk.",
        "..kkccaaaaaabbk.",
        "...kcccaaabbbbk.",
        "...kaakkkkkabbk.",
        "...kabk..kabkbk.",
        "...kabk..kabkbk.",
        "...kkkk..kkkkkk.",
    ),
    "ghost" to Sprite(
        ".....kkkkkk.....",
        "....kccaaaak....",
        "...kccaaaaaak...",
        "...kcaaaaaaak...",
        "..kcakkaakkaak..",
        "..kaakwaakwaak..",
        "..kaakkaakkabk..",
        ".kkaaaaaaaaabkk.",
        "kaakaaakkaabkaak",
        "kaaaaaakkaabaabk",
        ".kkaaaaaaaabbkk.",
        "..kaaaaaaaabbk..",
        "..kabaabaaabbk..",
        "..kbkabkabkbbk..",
        "...k.kk.kk.kk...",
    ),
    "knight" to Sprite(
        ".......cc.......",
        "......cccc......",
        ".....kkkkkk.....",
        "....kmmmmmnk....",
        "....kmkkkknk....",
        "....kmkrkrnk....",
        ".k..kmmknmnk....",
        "kmk.kkmknnkk....",
        "kmkkaakkkkbbkkk.",
        "kmkaaammmmnbkaak",
        "kmksaammmnnbkack",
        "kmkkkaammnnbkaak",
        "ktk..kaaabbkkabk",
        ".k...knmkmnk.kk.",
        ".....knmkmnk....",
        "....kkkkkkkkk...",
    ),
    "dragon" to Sprite(
        ".k..k.......kk..",
        "kakkak....kkbk..",
        "kaaaaak..kbbbk..",
        "kakraaakkbcbbk..",
        "kaaaaaakbccbk...",
        "wkwaaaakcccbk...",
        "okkkaaaakccbk.k.",
        "oo.kkaaaakkk.kak",
        "o...kaaaaaakkkak",
        "....kccaaaaaaaak",
        "....kcccaaaaaabk",
        "....kcccaaabbbk.",
        "....kaakkkkabk..",
        "...kaabk.kaabk..",
        "...kkkkk.kkkkk..",
    ),
)

val plainTint = Tint(Color(0xFFD9C7A3), Color(0xFFB39C73), Color(0xFFE2A33C))

val buildingSprites = mapOf(
    "huerto" to Sprite(
        "................",
        "................",
        "...g....g....g..",
        "..ggg..ggg..ggg.",
        "...g....g....g..",
        "..gog..grg..gyg.",
        "...h....h....h..",
        "..ghg..ghg..ghg.",
        ".tttttttttttttt.",
        ".uuuuuuuuuuuuuu.",
        "..h.g..h.g..h.g.",
        ".tttttttttttttt.",
        ".uuuuuuuuuuuuuu.",
    ),
    "fragua" to Sprite(
        "..........nn....",
        "..........nnn...",
        ".........kkkk...",
        "...kkkkkkknmk...",
        "..knnnnnnnnmkk..",
        ".knnnnnnnnnnnnk.",
        "kkkkkkkkkkkkkkkk",
        ".kpppppppppppqk.",
        ".kpkkkkkppkkpqk.",
        ".kpkoyokppkkpqk.",
        ".kpkyoykppppqqk.",
        ".kpkoyokppppqqk.",
        ".kkkkkkkkkkkkkk.",
    ),
    "posada" to Sprite(
        ".......kk.......",
        ".....kkrrkk.....",
        "...kkrrrrrrkk...",
        ".kkrrrrrrrrrrkk.",
        "krrrrrrrrrrrrrrk",
        "kkkkkkkkkkkkkkkk",
        ".kpyypptuptuyyk.",
        ".kpyyppttptuyyk.",
        ".kppppppppppppk.",
        ".ktttttttttttuk.",
        ".kpyypkttukpyyk.",
        ".kpyypkttykpyyk.",
        ".kppppkttukpqqk.",
        ".kkkkkkkkkkkkkk.",
    ),
    "botica" to Sprite(
        ".......kk.......",
        "......kggk......",
        "....kkgggghk....",
        "...kggggggghk...",
        "..kggggggggghk..",
        ".kkkkkkkkkkkkkk.",
        "..kwwwwwwwwpk...",
        "..kwwwrrwwwpk...",
        "..kwwrrrrwwpk...",
        "..kwwwrrwwwpk...",
        "..kwwwwwktukk...",
        "..kwwwwwktukk...",
        "..kkkkkkkkkkk...",
    ),
    "ermita" to Sprite(
        ".......yy.......",
        "......kyyk......",
        "......knnk......",
        ".....knkkmk.....",
        ".....knyymk.....",
        "....kknnnmkk....",
        "...knnnnnnmmk...",
        "..kkkkkkkkkkkk..",
        "..kppppppppqqk..",
        "..kppkkkkkpqqk..",
        "..kppkttukpqqk..",
        "..kppkttukpqqk..",
        "..kkkkkkkkkkkk..",
    ),
    "atalaya" to Sprite(
        ".......k........",
        ".......krrr.....",
        ".......krr......",
        ".....kkkkkk.....",
        "...kkttttttkk...",
        "...kkkkkkkkkk...",
        "....kpykkypk....",
        "....kpkkkkpk....",
        "...kttttttttk...",
        "....kpppqqk.....",
        "....kpkkpqk.....",
        "....kpppqqk.....",
        "....kpppqqk.....",
        "....kptuqqk.....",
        "....kptuqqk.....",
        "....kkkkkkk.....",
    ),
    "altar" to Sprite(
        ".......yy.......",
        "......yoy.......",
        "..k...kyk...k...",
        ".kyk..kwk..kyk..",
        ".kwk..kwk..kwk..",
        ".kwk.kkkkk.kwk..",
        ".kkkkmmmmmkkkk..",
        "kmmmmmmmmmmmmmk.",
        "knnnnnnnnnnnnnk.",
        ".kkkkkkkkkkkkk..",
        "..kmrrrrrrrnk...",
        "..kmrrryrrrnk...",
        "..kmrryyyrrnk...",
        "..kmrrryrrrnk...",
        ".kkkkkkkkkkkkk..",
    ),
)

val familiarSprites = mapOf(
    "erizo" to Sprite("...ukuk...", "..ukukuku.", ".ukukukuku", ".sukukukuk", "sksukukuku", "kssskukuku", ".ss.sss.s."),
    "lechuza" to Sprite(".t....t.", ".tttttt.", "twwttwwt", "twkttkwt", ".ttyytt.", "utpppptu", "utptpptu", ".tppppt.", "..y..y.."),
    "sapo" to Sprite(".ww...ww..", ".wk...wk..", "gggggggggg", "gkkkkkkkgh", "ggppppgghh", "hggpppgghh", "hh.gg..hhh"),
    "topo" to Sprite("..nnnnn..", ".nnnnnnn.", "nnknnknnn", "nnnssnnnn", "nnnssnnnn", ".nnnnnnn.", "ss.nnn.ss"),
    "zorro" to Sprite("o..o......", "ooooo....w", "okokoo..oo", "ooooooo.oo", "wwkwoooooo", ".wwwwoooo.", "..o.o.o.o."),
)

val campfire = Sprite("...y....", "..yy.y..", "..yoyy..", ".yoooy..", ".yoroy..", "tuyrytut", ".tuuttu.")

/** Objetos del equipo, teñidos con el color de su rareza. */
val itemSprites = mapOf(
    Slot.ARMA to Sprite("..........kkk", ".........kcak", "........kcabk", ".......kcabk.", "......kcabk..", ".....kcabk...", ".kk.kcabk....", ".kykcabk.....", "..kyabk......", "..ktykk......", ".kttkyyk.....", "kttk.kkk.....", "kkk.........."),
    Slot.ARMADURA to Sprite(".kkk.....kkk.", "kcaak...kaabk", "kcaaakkkaaabk", "kcaaaaaaaaabk", "kkcaaaaaaabkk", ".kkcaaaaabkk.", "..kcaaaaabk..", "..kyyyyyyyk..", "..kcaaaaabk..", "..kcaaaaabk..", "..kcaaaabbk..", "..kkkkkkkkk.."),
    Slot.BOTAS to Sprite(".kkkkk.......", ".kcaabk.kkkk.", ".kyyyyk.kcabk", ".kcaabk.kyyyk", ".kcaabk.kcabk", ".kcaabkkkcabk", ".kcaaaakkcaak", ".kcaaaaakcaaa", ".kbbbbbbkbbbb", ".kuuuuuukuuuu", ".kkkkkkkkkkkk"),
    Slot.AMULETO to Sprite("...kkkkkk....", "..ky....yk...", ".ky......yk..", ".ky......yk..", ".ky......yk..", "..ky....yk...", "...kykkyk....", "...kkyykk....", "..kcaaabk....", "..kcawabk....", "..kaaaabk....", "...kabbk.....", "....kkk......"),
)

/** Iconos de la barra inferior. Se tiñen enteros con el color de la pestaña. */
val navIcons = mapOf(
    "camino" to Sprite("......aaaa", "......aaaa", "......a...", "..aaaaa...", ".aa.......", ".aa.......", "..aaaaaaa.", "........aa", "........aa", ".aaaaaaaa."),
    "heroe" to Sprite("...aaaa...", "..aaaaaa..", "..a.aa.a..", "..aaaaaa..", "...a..a...", ".aaaaaaaa.", "aaaaaaaaaa", "aa.aaaa.aa", "...aaaa...", "...a..a..."),
    "talentos" to Sprite("....aa....", "....aa....", ".....a....", "..aaaaaa..", "..a.a..a..", ".aa.a..aa.", ".aa.a..aa.", "..a.aa.a..", "..aaaaaa..", "....aa...."),
    "poblado" to Sprite("....aa....", "...aaaa...", "..aaaaaa..", ".aaaaaaaa.", "aaaaaaaaaa", ".aaaaaaaa.", ".aa.aa.aa.", ".aa.aa.aa.", ".aaaa..aa.", ".aaaa..aa."),
    "cronica" to Sprite("aaaa..aaaa", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "aaaa..aaaa", "....aa...."),
)
