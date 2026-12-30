package io.github.noafs.rphealth.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import io.github.noafs.rphealth.RPHealthApp
import io.github.noafs.rphealth.MainActivity
import io.github.noafs.rphealth.R
import io.github.noafs.rphealth.chosenLook
import io.github.noafs.rphealth.data.OptionalAccess
import io.github.noafs.rphealth.tr
import io.github.noafs.rphealth.ui.inksFor
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Los widgets, cada uno con lo que responde. */
enum class WidgetKind(private val es: String, private val en: String, val provider: Class<out AppWidgetProvider>) {
    /** ¿Cómo va el héroe? */
    HERO("El héroe", "The hero", HeroWidget::class.java),

    /** ¿Qué me viene bien hacer? */
    TODAY("Hoy puedes", "Today you can", TodayWidget::class.java),

    /** ¿Qué he hecho bien? */
    PRAISE("Bien hecho", "Well done", PraiseWidget::class.java),

    /** Un poco de los tres. */
    BIG("El grande", "The big one", BigWidget::class.java),

    /** ¿Cómo va el héroe, y qué me falta hoy? */
    DAY("El día", "The day", DayWidget::class.java);

    val label get() = tr(es, en)
}

class HeroWidget : Widget(WidgetKind.HERO)
class TodayWidget : Widget(WidgetKind.TODAY)
class PraiseWidget : Widget(WidgetKind.PRAISE)
class BigWidget : Widget(WidgetKind.BIG)
class DayWidget : Widget(WidgetKind.DAY)

/** Android lo despierta al ponerlo, más o menos cada hora y al cambiarlo de tamaño. */
abstract class Widget(private val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = later(context) { app ->
        app.repository.ensureLoaded()
        // Sin ese permiso, Health Connect no deja leer con el juego cerrado: se enseña lo último que se supo.
        if (canCatchUp(app)) withTimeoutOrNull(READ_MILLIS) { app.repository.sync(isAway = !app.isOpen) }
        draw(app, manager, kind, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = later(context) { app ->
        app.repository.ensureLoaded()
        draw(app, manager, kind, intArrayOf(id))
    }

    private suspend fun canCatchUp(app: RPHealthApp) = app.repository.save.value?.madeUpHealth == true || runCatching { app.health.background() }.getOrNull() == OptionalAccess.ON

    private fun later(context: Context, block: suspend (RPHealthApp) -> Unit) {
        val app = context.applicationContext as RPHealthApp
        val waiting = goAsync()
        app.scope.launch {
            try {
                block(app)
            } catch (e: Exception) {
                Log.w("RPHealth", "No se pudo dibujar un widget", e)
            } finally {
                waiting?.finish()
            }
        }
    }

    private companion object {
        /** Android da unos diez segundos. */
        const val READ_MILLIS = 7_000L
    }
}

/** Vuelve a dibujar todos los que haya puestos. */
fun drawWidgets(app: RPHealthApp) {
    // Hay aparatos sin pantalla de inicio que los admita.
    val manager = AppWidgetManager.getInstance(app) ?: return
    for (kind in WidgetKind.entries) {
        val ids = manager.getAppWidgetIds(ComponentName(app, kind.provider))
        if (ids.isNotEmpty()) draw(app, manager, kind, ids)
    }
}

/** De uno en uno, para que lo último que se dibuje sea siempre lo más nuevo. */
private val turn = Any()

private fun draw(app: RPHealthApp, manager: AppWidgetManager, kind: WidgetKind, ids: IntArray) = synchronized(turn) {
    val look = chosenLook.value
    val isNight = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    val now = app.repository.now()
    val face = Face(app, app.repository.engine, app.repository.save.value?.game, now, inksFor(look.theme, isNight), look.quietWidgets, look.easyText, radiusFor(app))
    val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    for (id in ids) {
        val sizes = sizesOf(manager.getAppWidgetOptions(id))
        fun views(size: SizeF): RemoteViews {
            val scale = min(app.resources.displayMetrics.density, sqrt(roomFor(app) / sizes.size / (size.width * size.height)))
            return RemoteViews(app.packageName, R.layout.widget).apply {
                setImageViewBitmap(R.id.widget, face.draw(kind, size.width, size.height, scale))
                setContentDescription(R.id.widget, face.reading(kind))
                setOnClickPendingIntent(R.id.widget, open)
            }
        }
        val all = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> RemoteViews(sizes.associateWith(::views))
            sizes.size == 2 -> RemoteViews(views(sizes[1]), views(sizes[0]))
            else -> views(sizes[0])
        }
        manager.updateAppWidget(id, all)
    }
}

/** Los tamaños que puede tener, en dp: de pie y tumbado, o los que diga la pantalla de inicio. */
private fun sizesOf(options: Bundle): List<SizeF> {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val told = @Suppress("DEPRECATION") options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        if (told.isNotEmpty()) return told.filter { it.width > 0 && it.height > 0 }.distinct().take(4).ifEmpty { listOf(USUAL) }
    }
    fun size(width: String, height: String) = SizeF(options.getInt(width).toFloat(), options.getInt(height).toFloat())
    val upright = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    val lying = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    return listOf(upright, lying).filter { it.width > 0 && it.height > 0 }.distinct().ifEmpty { listOf(USUAL) }
}

/** Desde Android 12, la pantalla de inicio recorta las esquinas con esta curva, en dp. */
private fun radiusFor(app: RPHealthApp): Float = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) SQUARE else
    app.resources.run { getDimension(android.R.dimen.system_app_widget_background_radius) / displayMetrics.density }.coerceIn(SQUARE, 28f)

/** Un par de peldaños, como las tarjetas del juego. */
private const val SQUARE = 6f

private val USUAL = SizeF(320f, 120f)

/** Android rechaza un widget cuyos dibujos sumen más de una pantalla y media. Se deja margen. */
private fun roomFor(app: RPHealthApp): Float = app.resources.displayMetrics.run { widthPixels.toFloat() * heightPixels }

fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true

/** Le pide a la pantalla de inicio que lo ponga. Ella pregunta a la persona. */
fun pin(context: Context, kind: WidgetKind) {
    AppWidgetManager.getInstance(context)?.requestPinAppWidget(ComponentName(context, kind.provider), null, null)
}
