package com.lockedin.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lockedin.app.MainActivity
import com.lockedin.app.R
import com.lockedin.app.db.Db
import com.lockedin.app.db.int
import com.lockedin.app.db.str
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Users
import com.lockedin.app.models.dayKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Calendar

/** Preferencia guardada en `users/{uid}.recordatorio`. */
data class ReminderSettings(val activo: Boolean, val hora: Int, val minuto: Int)

val DEFAULT_REMINDER = ReminderSettings(activo = false, hora = 20, minuto = 0)

data class ReminderContent(val title: String, val body: String)

/** Reto del día al programar el aviso: el botón "Hecho" lo cumple sin abrir la app. */
data class DailyReminder(val axisLabel: String, val title: String, val doneKey: String)

/**
 * Aviso diario en el teléfono (antes expo-notifications con trigger DAILY).
 * Se programa con AlarmManager; el texto se guarda en SharedPreferences para que el
 * receptor lo muestre aunque la app esté cerrada.
 */
object Reminders {
    private const val CHANNEL_ID = "recordatorios"
    private const val PREFS = "recordatorio"
    private const val NOTIFICATION_ID = 2001

    private const val ACTION_DONE = "com.lockedin.app.RETO_HECHO"

    /** Texto del aviso según la racha, el reto del día y los retos pendientes al momento de programarlo. */
    fun content(racha: Int, pendingHashtags: List<String>, dailyTitle: String): ReminderContent {
        val challenge = pendingHashtags.firstOrNull()
        val extra = if (challenge != null) " Y no olvides tu check-in de $challenge." else ""
        return ReminderContent(
            title = if (racha >= 2) "No rompas tu racha de $racha días 🔥" else "Tu yo de mañana te lo va a agradecer",
            body = "Reto del día: $dailyTitle. Si ya lo hiciste, márcalo aquí mismo.$extra",
        )
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Recordatorio diario", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    /**
     * Programa (o cancela) el aviso diario. Nunca pide permiso: si no lo hay, no programa nada.
     * Se llama al abrir la app para refrescar el texto con la racha actual.
     */
    fun sync(context: Context, settings: ReminderSettings?, content: ReminderContent, daily: DailyReminder) {
        cancel(context)
        val active = settings?.activo == true
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("activo", active)
            .putInt("hora", settings?.hora ?: DEFAULT_REMINDER.hora)
            .putInt("minuto", settings?.minuto ?: DEFAULT_REMINDER.minuto)
            .putString("title", content.title)
            .putString("body", content.body)
            .putString("eje", daily.axisLabel)
            .putString("reto", daily.title)
            .putString("retoDelDia", daily.doneKey)
            .apply()
        if (!active || !hasPermission(context)) return
        ensureChannel(context)
        scheduleNext(context)
    }

    /** Siguiente aviso a la hora guardada (hoy si aún no pasa, si no mañana). */
    fun scheduleNext(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean("activo", false)) return
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, prefs.getInt("hora", DEFAULT_REMINDER.hora))
            set(Calendar.MINUTE, prefs.getInt("minuto", DEFAULT_REMINDER.minuto))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        val alarm = context.getSystemService(AlarmManager::class.java)
        // Ventana de 10 minutos: no requiere el permiso de alarmas exactas.
        alarm.setWindow(AlarmManager.RTC_WAKEUP, next.timeInMillis, 10 * 60 * 1000L, pendingIntent(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    internal fun show(context: Context) {
        if (!hasPermission(context)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        ensureChannel(context)
        val body = prefs.getString("body", null) ?: "Registra un avance hoy."
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(prefs.getString("title", null) ?: "Locked In")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
        // Si el reto del día ya está cumplido, el aviso no ofrece el botón.
        if (prefs.getString("retoDelDia", "") != dayKey()) {
            val done = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, ReminderActionReceiver::class.java).setAction(ACTION_DONE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(NotificationCompat.Action.Builder(0, "Hecho ✓", done).build())
        }
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // El permiso se revocó entre la revisión y el aviso.
        }
    }

    /** Cumple el reto del día desde el botón "Hecho" y cambia el aviso por la confirmación. */
    internal suspend fun completeFromNotification(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val uid = runCatching { Db.auth.currentUser?.uid }.getOrNull()
        val (title, body) = if (uid == null) {
            "Inicia sesión en Locked In" to "Abre la app para registrar tu reto del día."
        } else {
            try {
                val data = Db.user(uid).get().await().data ?: emptyMap()
                val axis = Axis.of(prefs.getString("eje", null))
                if (data.str("retoDelDia") != dayKey()) {
                    Users.recordAxisProgress(uid, axis, "Reto del día: ${prefs.getString("reto", null) ?: axis.label}", dailyChallenge = true)
                }
                val racha = Db.user(uid).get().await().data?.int("racha") ?: 0
                prefs.edit().putString("retoDelDia", dayKey()).apply()
                "Reto del día cumplido ✓" to "+5 puntos en ${axis.label}. Racha de $racha ${if (racha == 1) "día" else "días"} 🔥"
            } catch (e: Exception) {
                "No se pudo registrar" to "Abre Locked In y márcalo desde Inicio."
            }
        }
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(15_000L)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }
}

/** Botón "Hecho" del aviso diario: registra el reto del día sin abrir la app. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                Reminders.completeFromNotification(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Muestra el aviso y programa el del día siguiente. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.show(context)
        Reminders.scheduleNext(context)
    }
}

/** Al reiniciar el teléfono, vuelve a programar los avisos (racha y frase del día). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Reminders.scheduleNext(context)
            MorningQuote.scheduleNext(context)
        }
    }
}
