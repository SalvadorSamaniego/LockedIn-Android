package com.lockedin.app.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lockedin.app.MainActivity
import com.lockedin.app.R
import com.lockedin.app.db.Db
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Users
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** Sesión de enfoque en curso. Corriendo: [endAt]; en pausa: [remainingMs]. */
data class FocusSession(
    val id: String,
    val axis: Axis,
    val minutes: Int,
    val endAt: Long,
    val remainingMs: Long,
    val paused: Boolean,
) {
    fun remaining(now: Long = System.currentTimeMillis()): Long = if (paused) remainingMs else maxOf(0L, endAt - now)
    val totalMs: Long get() = minutes * 60_000L
}

/** Sesión terminada, para celebrar en pantalla. */
data class FocusResult(val axis: Axis, val minutes: Int)

/**
 * Cronómetro de enfoque. Se guarda en SharedPreferences para sobrevivir si se cierra la app;
 * al terminar avisa con una notificación y da los puntos (una sola vez por sesión).
 */
object FocusTimer {
    private const val PREFS = "enfoque"
    private const val CHANNEL_RUNNING = "enfoque_activo"
    private const val CHANNEL_DONE = "enfoque_fin"
    private const val NOTIFICATION_ID = 2003
    val DURATIONS = listOf(15, 25, 50)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _session = MutableStateFlow<FocusSession?>(null)
    val session: StateFlow<FocusSession?> = _session
    private val _result = MutableStateFlow<FocusResult?>(null)
    val result: StateFlow<FocusResult?> = _result

    /** Carga la sesión guardada (al abrir la app). */
    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getString("id", null)
        _session.value = id?.let {
            FocusSession(
                id = it,
                axis = Axis.orNull(p.getString("eje", null)) ?: Axis.PROFESIONAL,
                minutes = p.getInt("minutos", 25),
                endAt = p.getLong("endAt", 0L),
                remainingMs = p.getLong("restante", 0L),
                paused = p.getBoolean("pausa", false),
            )
        }
        checkDue(context)
    }

    private fun save(context: Context, session: FocusSession?) {
        _session.value = session
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear()
        if (session != null) {
            edit.putString("id", session.id).putString("eje", session.axis.label).putInt("minutos", session.minutes)
                .putLong("endAt", session.endAt).putLong("restante", session.remainingMs).putBoolean("pausa", session.paused)
        }
        edit.apply()
    }

    fun start(context: Context, minutes: Int, axis: Axis) {
        _result.value = null
        val session = FocusSession(UUID.randomUUID().toString(), axis, minutes, System.currentTimeMillis() + minutes * 60_000L, 0L, false)
        save(context, session)
        schedule(context, session)
    }

    fun pause(context: Context) {
        val s = _session.value ?: return
        if (s.paused) return
        save(context, s.copy(paused = true, remainingMs = s.remaining()))
        unschedule(context)
    }

    fun resume(context: Context) {
        val s = _session.value ?: return
        if (!s.paused) return
        val next = s.copy(paused = false, endAt = System.currentTimeMillis() + s.remainingMs, remainingMs = 0L)
        save(context, next)
        schedule(context, next)
    }

    /** Abandonar: no da puntos. */
    fun cancel(context: Context) {
        save(context, null)
        unschedule(context)
    }

    fun clearResult() {
        _result.value = null
    }

    /** Si ya se cumplió el tiempo, cierra la sesión y da la recompensa. Devuelve true si terminó. */
    @Synchronized
    fun checkDue(context: Context): Boolean {
        val s = _session.value ?: return false
        if (s.paused || s.remaining() > 0) return false
        save(context, null)
        unschedule(context)
        val result = FocusResult(s.axis, s.minutes)
        _result.value = result
        showDone(context, result)
        val uid = runCatching { Db.auth.currentUser?.uid }.getOrNull()
        if (uid != null) {
            scope.launch { runCatching { Users.completeFocusSession(uid, s.axis, s.minutes, s.id) } }
        }
        return true
    }

    // MARK: Notificaciones

    private fun channels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "Sesión de enfoque en curso", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "Fin de la sesión de enfoque", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        3,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun alarmIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        3,
        Intent(context, FocusReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Cuenta regresiva en la barra de notificaciones y alarma al terminar. */
    private fun schedule(context: Context, s: FocusSession) {
        context.getSystemService(AlarmManager::class.java)
            .setWindow(AlarmManager.RTC_WAKEUP, s.endAt, 60_000L, alarmIntent(context))
        if (!Reminders.hasPermission(context)) return
        channels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Sesión de enfoque · ${s.axis.label}")
            .setContentText("Locked In. Deja el celular y concéntrate.")
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setWhen(s.endAt)
            .setShowWhen(true)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openApp(context))
            .build()
        notify(context, notification)
    }

    private fun unschedule(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmIntent(context))
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun showDone(context: Context, result: FocusResult) {
        if (!Reminders.hasPermission(context)) return
        channels(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("¡Sesión completa! +10 puntos")
            .setContentText("${result.minutes} minutos de enfoque en ${result.axis.label}. Tu racha suma.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        notify(context, notification)
    }

    private fun notify(context: Context, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }
}

/** Fin del cronómetro con la app cerrada: cierra la sesión, da los puntos y avisa. */
class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FocusTimer.load(context)
    }
}
