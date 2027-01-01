package io.github.noafs.rphealth.calm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import io.github.noafs.rphealth.MainActivity
import io.github.noafs.rphealth.R
import io.github.noafs.rphealth.RPHealthApp
import io.github.noafs.rphealth.tr
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

/** Lleva la cuenta de la meditación y toca el cuenco con la pantalla apagada. Solo vive mientras dura. */
class CalmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /** La última vez que se ha pedido empezar. */
    @Volatile private var last = 0
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTICE, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(NOTICE, notice())
        last = startId
        if (awake != null) return START_NOT_STICKY
        // Sin esto el teléfono se duerme y el cuenco del final sonaría tarde. Con límite, por si algo falla.
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RPHealth:meditar").apply { acquire((Meditation.LONGEST + 2) * 60_000L) }
        // Si vuelve a empezar mientras suena el cuenco del final, sigue con la nueva.
        scope.launch { do sit() while (!stopSelfResult(last)) }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        // Si la para Android, cuenta lo hecho.
        (application as RPHealthApp).meditation.end()
        scope.cancel()
        awake?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    private suspend fun sit() = coroutineScope {
        val meditation = (application as RPHealthApp).meditation
        val speaker = getSystemService(AudioManager::class.java)
        val bowl = launch { Bowl.strike(speaker) }
        val guide = meditation.round.value?.takeIf { it.buzzes }?.let { round -> Buzzer.of(this@CalmService)?.let { launch { it.follow { meditation.gone(round) } } } }
        while (true) {
            val round = meditation.round.value ?: break
            val left = round.length - meditation.gone(round)
            if (left <= 0) { meditation.end(); break }
            // Si la persona la termina antes, no hay que esperar a la próxima nota.
            withTimeoutOrNull(min(left, MARK_MILLIS)) { meditation.round.first { it == null } }
            meditation.mark()
        }
        bowl.cancel()
        guide?.cancel()
        val end = launch { Bowl.strike(speaker) }
        withTimeoutOrNull(Bowl.SECONDS * 1_000L) { meditation.round.first { it != null } }
        end.cancel()
    }

    private fun notice(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, tr("Meditación", "Meditation"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome).setContentTitle(tr("Meditando junto al fuego", "Meditating by the fire"))
            .setContentText(tr("Toca para volver al juego.", "Tap to go back to the game.")).setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        private const val CHANNEL = "meditacion"
        private const val NOTICE = 1
        private const val MARK_MILLIS = 20_000L

        fun start(context: Context) { context.startForegroundService(Intent(context, CalmService::class.java)) }
    }
}
