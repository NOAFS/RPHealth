package io.github.noafs.rphealth.sound

/**
 * Una pieza que se repite. Cada compás tiene ocho pasos de [step] segundos. En [melody], «-» alarga la nota y «.» calla.
 * [arpeggio] recorre las notas del acorde y [bass] su raíz (0), su quinta (1) o su octava (2); en los dos, «-» y «.» son lo mismo.
 * En [drums], «k» es el bombo, «s» la caja y «h» el platillo.
 */
class Song(
    val step: Double,
    val melody: List<String>,
    val chords: List<String>,
    private val arpeggio: String,
    private val bass: String,
    private val drums: String,
    private val lead: Wave = Wave.THIN,
    private val peak: Double = 0.5,
) {
    init { require(melody.size == chords.size && melody.all { it.split(' ').size == STEPS }) { "Los compases no cuadran" } }

    val seconds get() = melody.size * STEPS * step

    /** [shift] la sube o la baja en semitonos y [speed] la acelera. */
    fun render(shift: Int = 0, speed: Double = 1.0): ShortArray {
        val step = step / speed
        val chip = Chip((melody.size * STEPS * step * RATE).toInt(), loops = true)
        play(chip, step, melody.flatMap { it.split(' ') }) { _, note, start, length ->
            chip.tone(lead, start, length * 0.95, pitch(note, shift), volume = 0.30, fade = 0.5)
        }
        fun pattern(line: String) = List(melody.size) { line.split(' ') }.flatten()
        play(chip, step, pattern(arpeggio)) { bar, n, start, length ->
            chip.tone(Wave.PULSE, start, length * 0.8, chordNote(chords[bar], n.toInt(), 4, shift), volume = 0.10, fade = 1.5)
        }
        play(chip, step, pattern(bass)) { bar, n, start, length ->
            chip.tone(Wave.TRIANGLE, start, length * 0.9, chordNote(chords[bar], listOf(0, 2, 3)[n.toInt()], 2, shift), volume = 0.42, fade = 0.4)
        }
        play(chip, step, pattern(drums)) { _, hit, start, _ ->
            when (hit) {
                "k" -> chip.tone(Wave.TRIANGLE, start, 0.12, 160.0, 45.0, volume = 0.55)
                "s" -> chip.tone(Wave.NOISE, start, 0.11, 7_000.0, volume = 0.13, fade = 2.0)
                else -> chip.tone(Wave.NOISE, start, 0.03, 16_000.0, volume = 0.05, fade = 2.0)
            }
        }
        return chip.samples(peak)
    }

    /** Junta cada nota con lo que se alarga y dice en qué compás va. */
    private fun play(chip: Chip, step: Double, line: List<String>, note: (bar: Int, what: String, start: Double, length: Double) -> Unit) {
        line.forEachIndexed { i, what ->
            if (what != "-" && what != ".") note(i / STEPS, what, i * step, (1 + line.drop(i + 1).takeWhile { it == "-" }.size) * step)
        }
    }

    companion object {
        const val STEPS = 8

        /** Las tres notas de un acorde como «C», «Am» o «F#m», en semitonos desde do. */
        fun triad(chord: String): List<Int> {
            val root = NOTES.indexOf(chord.removeSuffix("m"))
            return listOf(root, root + if (chord.endsWith("m")) 3 else 4, root + 7)
        }

        /** La nota número [n] del acorde, que sigue en la octava de arriba. */
        private fun chordNote(chord: String, n: Int, octave: Int, shift: Int): Double {
            val three = triad(chord)
            return pitch("C$octave", three[n % 3] + 12 * (n / 3) + shift)
        }
    }
}

/** Compuestas para este juego. */
object Songs {
    /** De camino: paso tranquilo. */
    val road = Song(
        step = 0.27,
        melody = listOf(
            "E5 - G5 - E5 - C5 D5", "D5 - - - B4 - D5 -", "C5 - E5 - A5 - G5 E5", "F5 - - - A4 - C5 -",
            "E5 - G5 - C6 - G5 E5", "D5 - G5 - F5 - D5 -", "C5 - A4 - C5 D5 F5 -", "G5 - - - D5 - . .",
            "A5 - - G5 E5 - C5 -", "G5 - - E5 B4 - E5 -", "F5 - A5 - G5 F5 E5 F5", "E5 - - - C5 - . .",
            "D5 - F5 - A5 - F5 D5", "C5 - E5 - A5 - - -", "A5 G5 F5 - C5 - F5 -", "G5 - D5 - B4 - D5 -",
        ),
        chords = listOf("C", "G", "Am", "F", "C", "G", "F", "G", "Am", "Em", "F", "C", "Dm", "Am", "F", "G"),
        arpeggio = "0 1 2 1 0 1 2 1", bass = "0 - - 0 1 - 1 -", drums = "k . h . s . h .",
    )

    val fight = Song(
        step = 0.19,
        melody = listOf(
            "A4 A4 E5 - D5 C5 B4 C5", "A4 - C5 - E5 - A5 -", "F5 - E5 F5 A5 - F5 -", "G5 - F5 E5 D5 - B4 -",
            "A4 A4 E5 - D5 C5 B4 C5", "E5 - A5 - G5 E5 C5 -", "F5 - A5 - C6 - A5 F5", "E5 - G#5 - B5 - - -",
            "D5 - F5 D5 A5 - F5 -", "D5 F5 A5 - G5 F5 E5 D5", "C5 - E5 C5 A5 - E5 -", "C5 E5 A5 - G5 E5 D5 C5",
            "F5 F5 C5 - F5 - A5 -", "G5 G5 D5 - G5 - B5 -", "B5 - G#5 - E5 - G#5 -", "B5 A5 G#5 F5 E5 D5 C5 B4",
        ),
        chords = listOf("Am", "Am", "F", "G", "Am", "Am", "F", "E", "Dm", "Dm", "Am", "Am", "F", "G", "E", "E"),
        arpeggio = "0 2 1 2 0 2 1 2", bass = "0 0 2 0 0 0 2 1", drums = "k h s h k k s h", lead = Wave.PULSE,
    )

    /** Al fuego, sin tambores. */
    val camp = Song(
        step = 0.42,
        melody = listOf(
            "A4 - - C5 - - F5 -", "E5 - - - C5 - - -", "D5 - - F5 - - A5 -", "E5 - - - - - . .",
            "D5 - - F5 - - D5 -", "C5 - - - A4 - - -", "A#4 - - D5 - - G5 -", "E5 - - - C5 - . .",
        ),
        chords = listOf("F", "C", "Dm", "Am", "A#", "F", "Gm", "C"),
        arpeggio = "0 1 2 3 2 1 2 1", bass = "0 - - - 1 - - -", drums = ". . . . . . . .", lead = Wave.PULSE, peak = 0.4,
    )

    val village = Song(
        step = 0.23,
        melody = listOf(
            "G4 - B4 D5 G5 - D5 -", "E5 - C5 E5 G5 - E5 -", "D5 - B4 D5 G5 - B5 -", "A5 - F#5 - D5 - . .",
            "G4 - B4 D5 G5 - D5 -", "E5 - G5 E5 C6 - G5 -", "F#5 - A5 - F#5 E5 D5 F#5", "G5 - - - D5 - . .",
            "B5 - G5 - E5 - G5 -", "D5 - F#5 - B5 - F#5 -", "G5 - E5 - C5 - E5 -", "D5 - - - B4 - D5 -",
            "E5 - G5 E5 C5 - E5 -", "D5 - G5 - B5 - G5 -", "A5 - E5 - C5 - E5 -", "D5 E5 F#5 A5 F#5 - D5 -",
        ),
        chords = listOf("G", "C", "G", "D", "G", "C", "D", "G", "Em", "Bm", "C", "G", "C", "G", "Am", "D"),
        arpeggio = ". 1 . 2 . 1 . 2", bass = "0 - 1 - 0 - 1 -", drums = "k . h h s . h .", lead = Wave.REEDY,
    )

    val all = mapOf("camino" to road, "combate" to fight, "campamento" to camp, "poblado" to village)
}

/** Los ruidos sueltos. Cada nota es onda, principio y final en hercios, y segundos; van una detrás de otra. */
enum class Effect(private val volume: Double, private vararg val notes: Note) {
    TAP(0.35, Note(Wave.PULSE, 660.0, 880.0, 0.04)),
    HIT(0.8, Note(Wave.NOISE, 9_000.0, 2_500.0, 0.09), Note(Wave.TRIANGLE, 220.0, 70.0, 0.08)),
    HURT(0.8, Note(Wave.THIN, 330.0, 110.0, 0.14), Note(Wave.NOISE, 3_000.0, 1_000.0, 0.06)),
    MISS(0.4, Note(Wave.NOISE, 3_000.0, 14_000.0, 0.13)),
    SPELL(0.6, Note(Wave.REEDY, 440.0, 1_320.0, 0.14), Note(Wave.REEDY, 1_320.0, 1_760.0, 0.12)),
    HEAL(0.6, Note(Wave.TRIANGLE, 523.3, 523.3, 0.08), Note(Wave.TRIANGLE, 659.3, 659.3, 0.08), Note(Wave.TRIANGLE, 784.0, 784.0, 0.16)),
    /** Un sorbo y tres tragos. */
    SIP(0.7, Note(Wave.NOISE, 2_500.0, 7_000.0, 0.22), *Array(3) { listOf(Note(Wave.TRIANGLE, 170.0, 420.0, 0.08), Note(Wave.TRIANGLE, 420.0, 130.0, 0.09)) }.flatMap { it }.toTypedArray()),
    VICTORY(0.7, *tune(Wave.THIN, 0.10, "G4", "C5", "E5") + tune(Wave.THIN, 0.15, "G5", "E5") + tune(Wave.THIN, 0.35, "G5")),
    DEFEAT(0.7, *tune(Wave.PULSE, 0.17, "E4", "D#4", "D4") + tune(Wave.PULSE, 0.4, "C#4")),
    NEWS(0.7, *tune(Wave.THIN, 0.09, "C5", "E5", "G5", "C6", "G5") + tune(Wave.THIN, 0.30, "C6"));

    class Note(val wave: Wave, val from: Double, val to: Double, val seconds: Double)

    val samples: ShortArray by lazy {
        val chip = Chip((notes.sumOf { it.seconds } * RATE).toInt())
        var at = 0.0
        for (n in notes) { chip.tone(n.wave, at, n.seconds, n.from, n.to, 1.0); at += n.seconds }
        chip.samples(volume)
    }
}

private fun tune(wave: Wave, each: Double, vararg names: String) = Array(names.size) { i -> pitch(names[i]).let { Effect.Note(wave, it, it, each) } }
