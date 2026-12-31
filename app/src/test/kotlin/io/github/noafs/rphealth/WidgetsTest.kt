package io.github.noafs.rphealth

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import io.github.noafs.rphealth.core.Content
import io.github.noafs.rphealth.core.DayLedger
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.EventKind
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.Language
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.ui.inksFor
import io.github.noafs.rphealth.widget.Face
import io.github.noafs.rphealth.widget.WidgetKind
import io.github.noafs.rphealth.widget.drawWidgets
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Las capturas quedan en app/build/capturas/widgets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "es-w393dp-h851dp-xhdpi")
class WidgetsTest {
    private val app = ApplicationProvider.getApplicationContext<TestApp>()
    private val today = LocalDate.of(2027, 3, 20)
    private val now = today.atTime(19, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val sizes = mapOf(WidgetKind.HERO to (340f to 110f), WidgetKind.TODAY to (340f to 110f), WidgetKind.PRAISE to (340f to 64f), WidgetKind.BIG to (340f to 200f), WidgetKind.DAY to (340f to 200f))

    @After fun back() { chosenLanguage.value = null; chosenLook.value = Look() }

    /** Alguien que se mueve casi todos los días. */
    private fun game(engine: Engine): GameState {
        val r = Random(3)
        val days = (0L..40L).associate { back ->
            val metrics = buildMap {
                put(Metric.STEPS, if (back == 0L) 7200.0 else r.nextInt(3000, 14000).toDouble())
                put(Metric.SLEEP_MIN, 450.0)
                if (back == 0L || r.nextInt(3) == 0) put(Metric.RUN_MIN, 40.0)
                if (r.nextInt(4) == 0 && back > 5) put(Metric.EXERCISE_MIN, 30.0)
                if (back % 3 == 1L) put(Metric.READING_PAGES, 25.0)
                if (back == 2L) put(Metric.EXERCISE_MIN, 45.0)
                if (back in 1..6 || r.nextInt(4) == 0) put(Metric.CALM_MIN, 12.0)
            }
            val marks = if (back == 0L) setOf(EventKind.VICTORY) else if (back % 6 == 1L) setOf(EventKind.LEVEL) else emptySet()
            today.minusDays(back).toString() to DayLedger(metrics, engine.stats.earned(metrics), marks = marks)
        }
        return engine.newGame("tejo", now, seed = 7, name = "Alba").copy(startDate = today.minusDays(60).toString(), lastTick = now, days = days)
    }

    private fun save(name: String, b: Bitmap) = File("build/capturas/widgets").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test
    fun `se dibujan en todos los temas idiomas y tamanos`() {
        for (l in Language.entries) {
            chosenLanguage.value = l
            val engine = Engine(Content.of(l))
            for (kind in WidgetKind.entries) {
                val (w, h) = sizes.getValue(kind)
                fun face(s: GameState?, theme: Theme = Theme.DARK, isQuiet: Boolean = false, radius: Float = 6f, at: Long = now, isEasy: Boolean = false) = Face(app, engine, s, at, inksFor(theme, true), isQuiet, isEasy, radius)
                val s = game(engine)
                save("${kind.name.lowercase()}-${l.code}", face(s).draw(kind, w, h, 2f))
                if (l == Language.ES) {
                    save("${kind.name.lowercase()}-facil", face(s, isEasy = true).draw(kind, w, h, 2f))
                    save("${kind.name.lowercase()}-alto", face(s).draw(kind, 340f, h + 110, 2f))
                    save("${kind.name.lowercase()}-estrecho", face(s).draw(kind, 180f, maxOf(h, 100f), 2f))
                    save("${kind.name.lowercase()}-tinta", face(s, Theme.EINK).draw(kind, w, h, 2f))
                    save("${kind.name.lowercase()}-sin-cifras", face(s, Theme.LIGHT, isQuiet = true).draw(kind, w, h, 2f))
                    save("${kind.name.lowercase()}-ayer", face(s, at = now + 86_400_000).draw(kind, w, h, 2f))
                    save("${kind.name.lowercase()}-curva", face(s, Theme.LIGHT, radius = 24f).draw(kind, w, h, 2f))
                    save("${kind.name.lowercase()}-vacio", face(null).draw(kind, w, h, 2f))
                }
                assertFalse(face(s, isQuiet = true).reading(kind).any(Char::isDigit))
                assertTrue(face(s, at = now + 86_400_000).reading(kind).isNotEmpty())
            }
        }
    }

    @Test
    fun `los que estan puestos cambian con la partida`() {
        chosenLanguage.value = Language.ES
        val manager = AppWidgetManager.getInstance(app)
        val shadow = shadowOf(manager)
        val ids = WidgetKind.entries.associateWith { shadow.createWidget(it.provider, R.layout.widget) }
        for ((kind, id) in ids) assertEquals(listOf(id), manager.getAppWidgetIds(ComponentName(app, kind.provider)).toList())
        fun said(kind: WidgetKind) = shadow.getViewFor(ids.getValue(kind)).let { it.findViewById<ImageView>(R.id.widget) ?: it }.contentDescription?.toString().orEmpty()
        runBlocking { app.repository.start("tejo", "Alba") }
        drawWidgets(app)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertTrue(said(WidgetKind.HERO), said(WidgetKind.HERO).startsWith("Alba"))
        assertTrue(said(WidgetKind.PRAISE).isNotEmpty())
    }
}
