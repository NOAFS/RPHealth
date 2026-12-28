package io.github.noafs.andanza.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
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
    'p' to Color(0xFFF0D8A8), 'q' to Color(0xFFC09858),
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

val heroSprites = mapOf(
    // Yelmo y escudo.
    "roble" to Sprite(
        "......kkkk......",
        ".....kcaaak.....",
        "....kcaaaabk....",
        "....kaaaaabk....",
        "....kkskskkk....",
        "....ksssssk.....",
        ".....kssskk.....",
        "...kkkaaabbkk...",
        "..kttkaaaabkmk..",
        ".ktccckaaabkmk..",
        ".ktcyckaaabkmk..",
        ".ktccckaaabsmk..",
        "..kttkaaabbktk..",
        "...kkkuukuuk....",
        "....kuukkuuk....",
        "....kkkk.kkkk...",
    ),
    // Capucha y dagas.
    "zarza" to Sprite(
        "......kkk.......",
        ".....kaaakk.....",
        "....kaaaaabk....",
        "...kaabbbbabk...",
        "...kabkskskbk...",
        "...kabssssskk...",
        "....kakkkkkk....",
        "....kaaaabk.....",
        "..mkaaaaaabk.m..",
        "..mkabcacabk.m..",
        "..msabaaabbksm..",
        "..tkkaaaabk.kt..",
        "....kaaaabbk....",
        "....kuukuukk....",
        "....kuukkuuk....",
        "....kkkk.kkkk...",
    ),
    // Barba y martillo.
    "yunque" to Sprite(
        ".............kkk",
        ".....kkkkk..kmmn",
        "....kooooook.kmn",
        "....kosssosk.ktk",
        "....kskskskk.ktk",
        "....kosssook.ktk",
        "....koooooo..ktk",
        "...kkaoooakkkktk",
        "..kaaaaoaaaabsk.",
        "..ksaapppaakktk.",
        "..kskapppabk.tk.",
        "...kkapppabk....",
        "....kyyyyybk....",
        "....kuukuuuk....",
        "....kuukkuuk....",
        "....kkkk.kkkk...",
    ),
    // Melena larga y báculo.
    "rocio" to Sprite(
        ".....kkkkk...cc.",
        "....kwwwwwk.cwwc",
        "...kwwwwwwwkcwwc",
        "...kwwssssk..cc.",
        "...kwskskskk.tk.",
        "...kwsssssk..tk.",
        "...kwwssskk..tk.",
        "...kwaaaaabk.tk.",
        "...kwacaaabbktk.",
        "...kwaacaakkstk.",
        "....kaaacabk.tk.",
        "....kaaaaabk.tk.",
        "...kaaaaaabbktk.",
        "...kaacaacabktk.",
        "...kaaaaaabbktk.",
        "...kkkkkkkkkkk..",
    ),
    // Cornamenta, barba de hojas y cayado.
    "bellota" to Sprite(
        "..t.t....t.t....",
        "..ttt....ttt.g..",
        "....tkkkkt..ggg.",
        "....kaaaakk..t..",
        "...kaaaaaabk.t..",
        "...kakskskbk.t..",
        "...kksssssk..t..",
        "....kghghgk..t..",
        "...kaghgggbk.t..",
        "...kaaghgabkst..",
        "...kacaaaabkkt..",
        "...kaaaacabk.t..",
        "...kaaaaaabk.t..",
        "....kuukuuk..t..",
        "....kuukkuuk....",
        "....kkkk.kkkk...",
    ),
    // Sombrero de punta y libro abierto.
    "tinta" to Sprite(
        ".......kk.......",
        "......kaak......",
        ".....kaaabk.....",
        ".....kacaabk....",
        "....kaaaaabk....",
        "..kkcccccccckk..",
        "...kkskskskk....",
        "....ksssssk.....",
        "....kssssk......",
        "...kaaaaabk.....",
        "..kwwwkwwwkbk...",
        "..kwpwkwpwksk...",
        "..kwwwkwwwkbk...",
        "...kkkakkkabk...",
        "...kaaaaaaabk...",
        "...kkkkkkkkkk...",
    ),
    // Capucha, calavera y guadaña.
    "osario" to Sprite(
        ".....kkkkk.mmmm.",
        "....kaaaaakkkkmm",
        "...kaabbbaak.tkm",
        "...kabwwwwbk.t.k",
        "...kabkwkwbk.t..",
        "...kabwwwwbk.t..",
        "...kaabwkwbk.t..",
        "....kaaaabk..t..",
        "...kaaacaabk.t..",
        "...kaaaaaabkwt..",
        "...kaacaaabkkt..",
        "...kaaaaaabk.t..",
        "...kaaacaabk.t..",
        "...kaaaaaabk.t..",
        "...kabaabaabkt..",
        "....k.kk.kk.k...",
    ),
    // Sombrero de ala, mochila y arco.
    "trocha" to Sprite(
        "......kkkk......",
        ".....kttttk.....",
        "...kkttttttkk...",
        "..kuuuuuuuuuuk..",
        "...kkskskskk....",
        "....ksssssk..t..",
        "..kkkksssk...kt.",
        ".kuuukaaabkk.k.t",
        ".kutukaaaabbkk.t",
        ".kutukaacabkss.t",
        ".kuuukaaaabk.k.t",
        "..kkkkaaabbk.kt.",
        "....kyyyyyk..t..",
        "....kuukuuk.....",
        "....kuukkuuk....",
        "....kkkk.kkkk...",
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
)

val familiarSprites = mapOf(
    "erizo" to Sprite("...ukuk...", "..ukukuku.", ".ukukukuku", ".sukukukuk", "sksukukuku", "kssskukuku", ".ss.sss.s."),
    "lechuza" to Sprite(".t....t.", ".tttttt.", "twwttwwt", "twkttkwt", ".ttyytt.", "utpppptu", "utptpptu", ".tppppt.", "..y..y.."),
    "sapo" to Sprite(".ww...ww..", ".wk...wk..", "gggggggggg", "gkkkkkkkgh", "ggppppgghh", "hggpppgghh", "hh.gg..hhh"),
    "topo" to Sprite("..nnnnn..", ".nnnnnnn.", "nnknnknnn", "nnnssnnnn", "nnnssnnnn", ".nnnnnnn.", "ss.nnn.ss"),
    "zorro" to Sprite("o..o......", "ooooo....w", "okokoo..oo", "ooooooo.oo", "wwkwoooooo", ".wwwwoooo.", "..o.o.o.o."),
)

val campfire = Sprite("...y....", "..yy.y..", "..yoyy..", ".yoooy..", ".yoroy..", "tuyrytut", ".tuuttu.")

/** Iconos de la barra inferior. Se tiñen enteros con el color de la pestaña. */
val navIcons = mapOf(
    "camino" to Sprite("......aaaa", "......aaaa", "......a...", "..aaaaa...", ".aa.......", ".aa.......", "..aaaaaaa.", "........aa", "........aa", ".aaaaaaaa."),
    "heroe" to Sprite("...aaaa...", "..aaaaaa..", "..a.aa.a..", "..aaaaaa..", "...a..a...", ".aaaaaaaa.", "aaaaaaaaaa", "aa.aaaa.aa", "...aaaa...", "...a..a..."),
    "talentos" to Sprite("....aa....", "....aa....", ".....a....", "..aaaaaa..", "..a.a..a..", ".aa.a..aa.", ".aa.a..aa.", "..a.aa.a..", "..aaaaaa..", "....aa...."),
    "poblado" to Sprite("....aa....", "...aaaa...", "..aaaaaa..", ".aaaaaaaa.", "aaaaaaaaaa", ".aaaaaaaa.", ".aa.aa.aa.", ".aa.aa.aa.", ".aaaa..aa.", ".aaaa..aa."),
    "cronica" to Sprite("aaaa..aaaa", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "a.a.aa.a.a", "a...aa...a", "aaaa..aaaa", "....aa...."),
)
