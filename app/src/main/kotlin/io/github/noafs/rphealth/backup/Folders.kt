package io.github.noafs.rphealth.backup

import android.util.Xml
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.text.Collator
import java.text.Normalizer
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

/** Lo que hay en una carpeta del servidor: las que tiene dentro y los archivos del juego, por su nombre sin la terminación. */
data class FolderList(val folders: List<String>, val files: List<String>) {
    /** Los nombres de copia que hay, cada uno una vez aunque tenga varios días. */
    val copies get() = files.map(::withoutDay).distinct()

    companion object {
        private val DAY = Regex("""-\d{4}-\d{2}-\d{2}$""")
        fun withoutDay(file: String) = file.replace(DAY, "")

        /** Lee la respuesta de WebDAV. null si no lo es: una web cualquiera también contesta. */
        fun read(answer: ByteArray): FolderList? {
            val found = try { entries(answer) } catch (_: XmlPullParserException) { return null } catch (_: IllegalArgumentException) { return null }
            // La carpeta misma viene en la lista, y es la del camino más corto. Compararlo con el pedido no vale detrás de un proxy.
            val depth = found.minOfOrNull { it.path.size } ?: return null
            val inside = found.filter { it.path.size == depth + 1 && !it.path.last().startsWith(".") }
            val order = Collator.getInstance()
            fun names(folders: Boolean) = inside.filter { it.isFolder == folders }.map { it.path.last() }
            return FolderList(names(true).sortedWith(order), names(false).filter { it.endsWith(Cloud.ENDING) }.map { it.removeSuffix(Cloud.ENDING) }.sortedWith(order))
        }

        private class Entry(val path: List<String>, val isFolder: Boolean)

        private fun entries(answer: ByteArray): List<Entry> {
            val xml = Xml.newPullParser().apply { setInput(ByteArrayInputStream(answer), null) }
            val out = mutableListOf<Entry>()
            var path = emptyList<String>()
            var isFolder = false
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.namespace != "DAV:") continue
                when (xml.eventType) {
                    XmlPullParser.START_TAG -> when (xml.name) {
                        "response" -> { path = emptyList(); isFolder = false }
                        "href" -> path = pathOf(xml.nextText())
                        "collection" -> isFolder = true
                    }
                    XmlPullParser.END_TAG -> if (xml.name == "response") out += Entry(path, isFolder)
                }
            }
            return out
        }

        /** Puede venir solo el camino o la dirección entera. */
        private fun pathOf(href: String): List<String> {
            val path = href.trim().let { if ("://" in it) it.substringAfter("://").substringAfter('/', "") else it }
            // Un «+» en una dirección es un «+», no un espacio.
            return path.split('/').filter { it.isNotEmpty() }.map { Normalizer.normalize(URLDecoder.decode(it.replace("+", "%2B"), "UTF-8"), Normalizer.Form.NFC) }
        }
    }
}

/** Por dónde va la persona al elegir carpeta. [list] es null mientras no se sabe qué hay en ella. */
data class Browsing(val folder: String, val list: FolderList? = null, val problem: CloudProblem? = null)
