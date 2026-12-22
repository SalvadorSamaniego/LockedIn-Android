package com.lockedin.app.handlers

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.db.remote.Query
import com.lockedin.app.auth.Session
import com.lockedin.app.auth.isWrongPassword
import com.lockedin.app.db.Db
import com.lockedin.app.db.fields
import com.lockedin.app.db.listen
import com.lockedin.app.db.str
import com.lockedin.app.models.Account
import com.lockedin.app.models.AppNotification
import com.lockedin.app.models.Moderation
import com.lockedin.app.models.Notifications
import com.lockedin.app.models.Target
import com.lockedin.app.models.Users
import com.lockedin.app.reminders.MorningQuote
import com.lockedin.app.reminders.MorningSettings
import com.lockedin.app.reminders.ReminderSettings
import com.lockedin.app.reminders.Reminders
import com.lockedin.app.templates.components.Alerts
import com.lockedin.app.db.remote.FirebaseTooManyRequestsException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Mis notificaciones (las 50 más recientes). */
class NotificationsViewModel : ViewModel() {
    var notifications by mutableStateOf<List<AppNotification>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf("")
        private set

    init {
        Session.current.uid?.let { uid ->
            viewModelScope.launch {
                Db.userCol(uid, "notifications").orderBy("createdAt", Query.Direction.DESCENDING).limit(50).listen()
                    .catch {
                        error = "No se pudieron cargar tus notificaciones."
                        loading = false
                    }
                    .collect { snapshot ->
                        notifications = snapshot.documents.map { Notifications.map(it.id, it.fields()) }
                        error = ""
                        loading = false
                    }
            }
        }
    }

    fun markRead(ids: List<String>) {
        val uid = Session.current.uid ?: return
        viewModelScope.launch {
            runCatching { Notifications.markRead(uid, ids) }.onFailure { Alerts.show("No se pudo actualizar", "Inténtalo de nuevo.") }
        }
    }
}

/** Ajustes: recordatorio, comodín, bloqueados, cerrar sesión y eliminar cuenta. */
class SettingsViewModel : ViewModel() {
    var saving by mutableStateOf(false)
        private set

    // Congelar racha
    var pauseOpen by mutableStateOf(false)
    var pauseSaving by mutableStateOf(false)
        private set

    fun pauseStreak(days: Int) {
        val state = com.lockedin.app.auth.Session.current
        val uid = state.uid ?: return
        val profile = state.profile ?: return
        pauseSaving = true
        viewModelScope.launch {
            try {
                com.lockedin.app.models.Users.pauseStreak(uid, profile, days)
                pauseOpen = false
            } catch (e: Exception) {
                com.lockedin.app.templates.components.Alerts.show("No se pudo pausar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                pauseSaving = false
            }
        }
    }

    fun resumeStreak() {
        val state = com.lockedin.app.auth.Session.current
        val uid = state.uid ?: return
        val pausa = state.profile?.pausa ?: return
        pauseSaving = true
        viewModelScope.launch {
            try {
                com.lockedin.app.models.Users.resumeStreak(uid, pausa)
                pauseOpen = false
            } catch (e: Exception) {
                com.lockedin.app.templates.components.Alerts.show("No se pudo reanudar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                pauseSaving = false
            }
        }
    }
    var blockedList by mutableStateOf<List<Target>>(emptyList())
        private set
    var deleteOpen by mutableStateOf(false)
    var password by mutableStateOf("")
    var deleting by mutableStateOf(false)
        private set
    var deleteError by mutableStateOf("")
        private set

    /** Ajuste pendiente mientras se pide el permiso de notificaciones. */
    var pendingReminder: ReminderSettings? = null

    init {
        Session.current.uid?.let { uid ->
            viewModelScope.launch {
                Db.userCol(uid, "blocked").listen().catch { blockedList = emptyList() }.collect { snapshot ->
                    blockedList = snapshot.documents.map { Target(it.id, it.fields().str("nombre", "Usuario")) }
                }
            }
        }
    }

    /** Necesita permiso si se activa el aviso en Android 13+ sin haberlo concedido. */
    fun needsPermission(context: Context, next: ReminderSettings): Boolean =
        next.activo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.hasPermission(context)

    fun save(next: ReminderSettings) {
        val uid = Session.current.uid ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                Users.updateReminder(uid, next)
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                saving = false
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        val next = pendingReminder ?: return
        pendingReminder = null
        if (granted) {
            save(next)
        } else {
            Alerts.show("Permiso necesario", "Activa las notificaciones de Locked In en los ajustes de tu teléfono para recibir el recordatorio.")
        }
    }

    /** Frase de la mañana: vive en el teléfono, no en el perfil. */
    var morning by mutableStateOf(MorningQuote.load(Db.context))
        private set

    /** Cambio pendiente de la frase mientras se pide el permiso de notificaciones. */
    var pendingMorning: MorningSettings? = null

    fun morningNeedsPermission(context: Context, next: MorningSettings): Boolean =
        next.activo && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.hasPermission(context)

    fun saveMorning(context: Context, next: MorningSettings) {
        MorningQuote.save(context, next)
        morning = next
    }

    fun onMorningPermissionResult(context: Context, granted: Boolean) {
        val next = pendingMorning ?: return
        pendingMorning = null
        saveMorning(context, next)
        if (!granted) {
            Alerts.show("Permiso necesario", "Activa las notificaciones de Locked In en los ajustes de tu teléfono para recibir la frase del día.")
        }
    }

    fun unblock(targetUid: String) {
        val uid = Session.current.uid ?: return
        viewModelScope.launch { runCatching { Moderation.unblock(uid, targetUid) } }
    }

    fun logout() {
        Alerts.confirm("Cerrar sesión", "¿Seguro que quieres salir de tu cuenta?", "Cerrar sesión") { Session.logout() }
    }

    fun closeDelete() {
        deleteOpen = false
        password = ""
        deleteError = ""
    }

    fun deleteAccount() {
        if (password.isEmpty() || deleting) return
        Alerts.confirm(
            "Eliminar cuenta",
            "Se borrarán tu perfil, tus logros, retos, metas y seguidores. No se puede deshacer.",
            "Eliminar para siempre",
        ) {
            deleting = true
            deleteError = ""
            viewModelScope.launch {
                try {
                    Account.delete(password)
                } catch (e: Exception) {
                    deleteError = when {
                        isWrongPassword(e) -> "La contraseña no es correcta."
                        e is FirebaseTooManyRequestsException -> "Demasiados intentos. Espera unos minutos."
                        else -> "No se pudo eliminar la cuenta. Revisa tu conexión e inténtalo de nuevo."
                    }
                    deleting = false
                }
            }
        }
    }
}
