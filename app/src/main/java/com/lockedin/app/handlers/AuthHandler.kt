package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.auth.authErrorMessage
import com.lockedin.app.models.Axis
import com.lockedin.app.models.COMMUNITIES
import com.lockedin.app.models.OnboardingAnswers
import com.lockedin.app.models.Users
import com.lockedin.app.db.Db
import com.lockedin.app.reminders.DEFAULT_MORNING
import com.lockedin.app.reminders.MorningQuote
import com.lockedin.app.reminders.MorningSettings
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.launch

/** Login y registro con email y contraseña. */
class LoginViewModel : ViewModel() {
    var isRegistering by mutableStateOf(false)
        private set
    var name by mutableStateOf("")
    var email by mutableStateOf("")
    var password by mutableStateOf("")
    var confirmPassword by mutableStateOf("")
    var error by mutableStateOf("")
        private set
    var submitting by mutableStateOf(false)
        private set

    fun toggleMode() {
        error = ""
        isRegistering = !isRegistering
    }

    fun submit() {
        error = ""
        val normalizedEmail = email.trim().lowercase()
        when {
            normalizedEmail.isEmpty() || password.isEmpty() || (isRegistering && name.isBlank()) -> {
                error = "Completa todos los campos para continuar."
                return
            }
            isRegistering && password != confirmPassword -> {
                error = "Las contraseñas no coinciden."
                return
            }
            isRegistering && password.length < 6 -> {
                error = "La contraseña debe tener al menos 6 caracteres."
                return
            }
        }
        submitting = true
        viewModelScope.launch {
            try {
                if (isRegistering) Session.register(name, normalizedEmail, password)
                else Session.login(normalizedEmail, password)
            } catch (e: Exception) {
                error = authErrorMessage(e)
            } finally {
                submitting = false
            }
        }
    }
}

/** Bienvenida en 5 pasos: propósito, ejes de enfoque, autoevaluación, comunidades y hora de despertar. */
class WelcomeViewModel : ViewModel() {
    companion object {
        const val MAX_FOCUS = 3
        val STEPS = listOf("Propósito", "Ejes", "Evaluación", "Comunidades", "Despertar")
        /** Opciones de "¿A qué hora despiertas?" (hora, minuto). */
        val WAKE_TIMES = listOf(5 to 0, 5 to 30, 6 to 0, 6 to 30, 7 to 0, 7 to 30, 8 to 0, 8 to 30, 9 to 0, 10 to 0)
        val PURPOSE_IDEAS = listOf(
            "Ser la mejor versión de mí para mi familia.",
            "Construir una carrera de la que me sienta orgulloso.",
            "Tener la salud y la energía para todo lo que quiero.",
            "Ser libre: no depender de nadie.",
        )
    }

    private val profile = Session.current.profile

    var step by mutableStateOf(0)
        private set
    var proposito by mutableStateOf(profile?.proposito.orEmpty())
    var focus by mutableStateOf(profile?.ejesFoco.orEmpty().mapNotNull { Axis.orNull(it) })
        private set
    var communities by mutableStateOf<List<String>>(emptyList())
        private set
    private var touchedCommunities = false
    var saving by mutableStateOf(false)
        private set
    /** Hora elegida para la frase de la mañana; null = no contestó (llega a las 7:00). */
    var wake by mutableStateOf<Pair<Int, Int>?>(null)
    /** "Del 1 al 10, ¿cómo estás en cada área?" (arranca en 5). */
    var evaluation by mutableStateOf(Axis.entries.associateWith { 5 })
        private set

    fun setEvaluation(axis: Axis, value: Int) {
        evaluation = evaluation + (axis to value.coerceIn(1, 10))
    }

    val firstName: String get() = profile?.nombre.orEmpty().trim().split(Regex("\\s+")).firstOrNull().orEmpty()

    val canContinue: Boolean
        get() = when (step) {
            0 -> proposito.trim().length >= 3
            1 -> focus.isNotEmpty()
            else -> true
        }

    /** Comunidades de los ejes elegidos primero; luego el resto. */
    val suggestedCommunities
        get() = COMMUNITIES.filter { it.axis in focus } + COMMUNITIES.filter { it.axis !in focus }

    fun toggleFocus(axis: Axis) {
        focus = when {
            axis in focus -> focus - axis
            focus.size >= MAX_FOCUS -> focus
            else -> focus + axis
        }
    }

    fun toggleCommunity(id: String) {
        touchedCommunities = true
        communities = if (id in communities) communities - id else communities + id
    }

    fun back() {
        if (step > 0) step -= 1
    }

    fun next() {
        if (step == 1 && !touchedCommunities) {
            // Preselecciona una comunidad por cada eje elegido.
            val perAxis = focus.mapNotNull { axis -> COMMUNITIES.firstOrNull { it.axis == axis }?.id }
            communities = (profile?.comunidades.orEmpty() + perAxis).distinct()
        }
        if (step < STEPS.lastIndex) step += 1 else finish()
    }

    fun finish(skip: Boolean = false) {
        if (saving) return
        val uid = Session.current.uid ?: return
        saving = true
        // La frase de la mañana queda activa: a la hora elegida o a las 7:00 si no contestó.
        val time = if (skip) null else wake
        MorningQuote.save(Db.context, MorningSettings(true, time?.first ?: DEFAULT_MORNING.hora, time?.second ?: DEFAULT_MORNING.minuto))
        viewModelScope.launch {
            try {
                Users.completeOnboarding(
                    uid,
                    if (skip) OnboardingAnswers("", emptyList(), emptyList()) else OnboardingAnswers(proposito, focus, communities, evaluation),
                )
                // La raíz pasa al inicio en cuanto el perfil marca la bienvenida como completada.
            } catch (e: Exception) {
                saving = false
                Alerts.show("No se pudo guardar", "Revisa tu conexión e inténtalo de nuevo.")
            }
        }
    }
}
