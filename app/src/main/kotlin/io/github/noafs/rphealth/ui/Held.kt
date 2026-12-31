package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.WeaponKind

/**
 * Cómo se le quita a un dibujo el arma con la que nació: se borra lo de [cut] y se cierra el contorno con [mend], «columna,fila y
 * color». El puño queda en [at], y ahí va la que lleve.
 */
class Grip(val at: Pair<Int, Int>, val cut: List<Pair<IntRange, IntRange>> = emptyList(), private val mend: String = "") {
    val mends: Map<Pair<Int, Int>, Char> by lazy {
        mend.split(' ').filter { it.isNotEmpty() }.associate { m -> m.dropLast(1).split(',').let { (x, y) -> x.toInt() to y.toInt() } to m.last() }
    }
}

/** El arma con la que está dibujado cada uno. La Arcanista y el Arcanista llevan su libro, que no es un arma. */
val drawnWith = mapOf(
    "filo" to WeaponKind.RAPIER,
    "egida" to WeaponKind.MACE,
    "yunque" to WeaponKind.AXE,
    "tejo" to WeaponKind.BOW,
    "zarza" to WeaponKind.TWIN,
    "rocio" to WeaponKind.FISTS,
    "bellota" to WeaponKind.CROOK,
    "osario" to WeaponKind.DAGGER,
)

val grips: Map<Figure, Map<String, Grip>> = mapOf(
    Figure.HERO to mapOf(
        "filo" to Grip(16 to 16, listOf(15..17 to 0..14, 14..19 to 15..15, 17..18 to 16..19, 15..16 to 19..20), "14,15k 15,15k 16,15k 17,16k 17,17k 16,18k"),
        "egida" to Grip(17 to 14, listOf(16..19 to 3..7, 16..18 to 8..13, 16..18 to 17..18), "17,13k 18,13k 17,16k"),
        "yunque" to Grip(17 to 13, listOf(15..19 to 0..5, 14..14 to 0..0, 16..18 to 6..10, 17..18 to 11..12, 16..18 to 16..20), "17,12k 17,15k"),
        "tejo" to Grip(16 to 12, listOf(15..19 to 0..11, 17..19 to 12..12, 15..19 to 13..22), "14,11k 15,11k 16,11k 17,12k 15,13s 16,13s 17,13k 15,14k 16,14k"),
        "zarza" to Grip(16 to 15, listOf(16..18 to 9..12, 17..18 to 13..14, 15..16 to 16..17, 0..3 to 18..22), "16,14k 15,16k 4,17k 1,18k 2,18k 3,18k"),
        "rocio" to Grip(17 to 16),
        "bellota" to Grip(18 to 15, listOf(17..19 to 0..13, 18..19 to 14..14, 18..19 to 17..17, 16..19 to 18..23), "18,14k 18,17k"),
        "tinta" to Grip(18 to 19),
        "osario" to Grip(15 to 16, listOf(13..17 to 17..17, 14..16 to 18..21, 15..16 to 22..23), "13,17k 14,17k 15,17k"),
    ),
    Figure.HEROINE to mapOf(
        "filo" to Grip(16 to 16, listOf(15..17 to 0..12, 16..17 to 13..14, 15..19 to 15..15, 17..18 to 16..19, 15..16 to 19..20), "15,15k 16,15k 17,16k 17,17k 16,18k"),
        "egida" to Grip(17 to 14, listOf(17..18 to 3..3, 16..19 to 4..4, 15..19 to 5..7, 16..18 to 8..13, 16..18 to 17..18), "17,13k 18,13k 17,16k"),
        "yunque" to Grip(17 to 13, listOf(15..19 to 0..5, 16..18 to 6..10, 17..18 to 11..12, 16..18 to 16..20), "17,12k 17,15k"),
        "tejo" to Grip(16 to 12, listOf(15..19 to 0..11, 17..19 to 12..12, 15..19 to 13..22), "14,11k 15,11k 16,11k 17,12k 15,13s 16,13s 17,13k 15,14k 16,14k"),
        "zarza" to Grip(16 to 15, listOf(16..18 to 9..11, 17..18 to 12..14, 15..16 to 16..17, 0..3 to 18..22), "16,14k 4,17k 1,18k 2,18k 3,18k"),
        "rocio" to Grip(16 to 16),
        "bellota" to Grip(18 to 15, listOf(17..19 to 0..13, 18..19 to 14..14, 18..19 to 17..17, 17..19 to 18..23), "18,14k 18,17k"),
        "tinta" to Grip(18 to 11, listOf(16..19 to 4..7)),
        "osario" to Grip(15 to 16, listOf(13..17 to 17..17, 14..16 to 18..21, 15..16 to 22..23), "13,17k 14,17k 15,17k"),
    ),
)

/** Un arma en la mano. El puño la coge por la columna [x] y la fila [y]. */
class Held(val art: Sprite, val x: Int, val y: Int)

/** Las que se llevan en una mano o ante el cuerpo. Las dagas gemelas, los puños y las garras se dibujan en las dos: ver [dressed]. */
val held = mapOf(
    WeaponKind.CLUB to Held(Sprite(".kkk.", "ktttk", "kttuk", "ktutk", "kttuk", "ktttk", "kttuk", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kkk."), 2, 10),
    WeaponKind.AXE to Held(Sprite("kkkkk", "kmmmk", "kmwmk", "kmwmk", ".kmmk", "kkkk.", ".kuk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kkk."), 2, 12),
    WeaponKind.GREATAXE to Held(Sprite(".kk.k.kk.", "kmmkukmmk", "kwmmtmmwk", "kwmmtmmwk", "kwmmtmmwk", "kmmkukmmk", ".kk.k.kk.", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...ktk...", "...kkk..."), 4, 14),
    WeaponKind.MACE to Held(Sprite(".kkk.", "kmmmk", "kmwmk", "kmmmk", ".kkk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kkk."), 2, 10),
    WeaponKind.SWORD to Held(Sprite("..k..", ".kwk.", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "kwwmk", "yyyyy", ".kuk.", ".kuk.", ".kyk.", "..k.."), 2, 12),
    WeaponKind.RAPIER to Held(Sprite("..k..", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", ".kwk.", "yyyyy", ".kuky", ".kuky", ".kyy.", "..k.."), 2, 14),
    WeaponKind.BOW to Held(Sprite("k....", "tk...", "wtk..", "wktk.", "w.ktk", "w.ktk", "w.ktk", "w.ktk", "w.ktk", "w.ktk", "w.ttk", "w.ttk", "w.ktk", "w.ktk", "w.ktk", "w.ktk", "w.ktk", "wktk.", "wtk..", "tk...", "k...."), 2, 10),
    WeaponKind.DAGGER to Held(Sprite("..k..", ".kwk.", ".kmk.", ".kmk.", ".kmk.", "yyyyy", ".kuk.", ".kuk.", "..k.."), 2, 6),
    WeaponKind.SICKLE to Held(Sprite("....kkkk..", "..kkyyyyk.", ".kyyykkyyk", "kyyk..kyyk", "kyk....kyk", ".k....kyyk", ".....kyyk.", ".....ktk..", ".....ktk..", ".....ktk..", ".....ktk..", ".....kkk.."), 6, 9),
    WeaponKind.STAFF to Held(Sprite(".kkk.", "ktttk", "kttuk", ".kuk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kyk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kuk.", ".kkk."), 2, 14),
    WeaponKind.BLADE to Held(Sprite(".kuk..", ".kuk..", "yyyyy.", ".kwzk.", ".kmzk.", "..kmzk", "..kmzk", "...kzk", "....k."), 2, 0),
    WeaponKind.CROOK to Held(Sprite(".kkkk..", "kttttk.", "ktkkttk", "kk..ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....kuk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....ktk", "....kkk"), 5, 12),
    WeaponKind.BRANCH to Held(Sprite(".kk.k..", "kggkgk.", ".kgkgk.", "..ktkkk", "..ktggk", ".kktkk.", "kggtk..", ".kktk..", "..ktk..", "..ktk..", "..ktk..", "..ktk..", "..kkk.."), 3, 10),
    WeaponKind.WAND to Held(Sprite("..e..", ".ewe.", "..e..", ".kyk.", ".ktk.", ".ktk.", ".ktk.", ".ktk.", ".kuk.", ".kkk."), 2, 8),
    WeaponKind.ORB to Held(Sprite("..kkk..", ".keeek.", "kewweik", "keweeik", "keeeiik", ".keiik.", "..kkk..", "..y.y.."), 3, 9),
    WeaponKind.STAR to Held(Sprite("...k...", "...yk..", "kkywykk", ".kyyyk.", ".kyyyk.", "kyk.kyk", ".k...k."), 3, 8),
    WeaponKind.QUILL to Held(Sprite("...kk", "..kwk", ".kwek", ".kwek", "kwek.", "kwek.", ".kwk.", ".kuk.", ".kuk.", "..k.."), 2, 7),
)
