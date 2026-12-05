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
import com.lockedin.app.models.DailyQuotes
import java.util.Calendar

/** Hora a la que llega la frase del día (la hora en que la persona despierta). */
data class MorningSettings(val activo: Boolean, val hora: Int, val minuto: Int)

/** Si la persona no contesta "¿A qué hora despiertas?", la frase llega a las 7:00 a. m. */
val DEFAULT_MORNING = MorningSettings(activo = true, hora = 7, minuto = 0)

/**
 * La frase del día en el celular, cada mañana. Se programa con AlarmManager y el texto se
 * calcula al momento de mostrarse, así siempre es la frase de ese día.
 * La configuración vive en el teléfono (SharedPreferences).
 */
object MorningQuote {
    private const val CHANNEL_ID = "frase_diaria"
    private const val PREFS = "frase_manana"
    private const val NOTIFICATION_ID = 2002
    private const val REQUEST_CODE = 1

    fun load(context: Context): MorningSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return MorningSettings(
            activo = prefs.getBoolean("activo", DEFAULT_MORNING.activo),
            hora = prefs.getInt("hora", DEFAULT_MORNING.hora),
            minuto = prefs.getInt("minuto", DEFAULT_MORNING.minuto),
        )
    }

    /** Guarda la hora (o la apaga) y vuelve a programar el aviso. */
    fun save(context: Context, settings: MorningSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("activo", settings.activo)
            .putInt("hora", settings.hora % 24)
            .putInt("minuto", settings.minuto % 60)
            .apply()
        sync(context)
    }

    /** Programa (o cancela) el aviso según lo guardado. Se llama al abrir la app. */
    fun sync(context: Context) {
        cancel(context)
        if (load(context).activo && Reminders.hasPermission(context)) scheduleNext(context)
    }

    /** Siguiente aviso a la hora guardada (hoy si aún no pasa, si no mañana). */
    fun scheduleNext(context: Context) {
        val settings = load(context)
        if (!settings.activo) return
        val next = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.hora)
            set(Calendar.MINUTE, settings.minuto)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        // Ventana de 5 minutos: no requiere el permiso de alarmas exactas.
        context.getSystemService(AlarmManager::class.java)
            .setWindow(AlarmManager.RTC_WAKEUP, next.timeInMillis, 5 * 60 * 1000L, pendingIntent(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            Intent(context, MorningQuoteReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    internal fun show(context: Context) {
        if (!Reminders.hasPermission(context)) return
        val quote = DailyQuotes.forDate()
        val body = if (quote.author.isEmpty()) quote.text else "${quote.text} — ${quote.author}"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Frase del día", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tu frase de hoy · ${quote.category.label}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // El permiso se revocó entre la revisión y el aviso.
        }
    }
}

/** Muestra la frase de hoy y programa la de mañana. */
class MorningQuoteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        MorningQuote.show(context)
        MorningQuote.scheduleNext(context)
    }
}
