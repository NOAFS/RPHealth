package io.github.noafs.rphealth.net

import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pasos de la conexión, para averiguar qué falla en un teléfono que no se tiene delante. Sin [file] no apunta nada. */
class Diary(private val file: File?) {
    private val mutableLines = MutableStateFlow(try { file?.takeIf { it.exists() }?.readLines().orEmpty() } catch (_: IOException) { emptyList() })
    val lines = mutableLines.asStateFlow()

    @Synchronized fun note(text: String) {
        if (file == null) return
        keep((mutableLines.value + "${LocalDateTime.now().format(TIME)} $text").takeLast(MAX_LINES))
    }

    @Synchronized fun clear() = keep(emptyList())

    private fun keep(lines: List<String>) {
        mutableLines.value = lines
        try { file?.writeText(lines.joinToString("\n")) } catch (_: IOException) { }
    }

    companion object {
        private const val MAX_LINES = 300
        private val TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")
        private val IPV4 = Regex("""\b\d{1,3}(\.\d{1,3}){3}\b""")
        private val IPV6 = Regex("""\b[0-9a-fA-F]{0,4}(:[0-9a-fA-F]{0,4}){3,7}\b""")
        private val HOST = Regex("""\b([\w-]+\.)+[a-zA-Z]{2,}\b""")

        /** Qué ha fallado y por qué, sin la dirección del servidor. */
        fun describe(e: Throwable): String = generateSequence(e) { it.cause }.take(4).joinToString(" < ") { x ->
            val message = x.message.orEmpty().replace(IPV6, "<ipv6>").replace(IPV4, "<ipv4>").replace(HOST, "<servidor>").take(160)
            if (message.isEmpty()) x.javaClass.simpleName else "${x.javaClass.simpleName} ($message)"
        }
    }
}
