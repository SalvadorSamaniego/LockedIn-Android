package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Habit
import com.lockedin.app.models.Users
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.launch

/** Ideas para arrancar cuando un eje todavía no tiene hábitos. */
val HABIT_IDEAS: Map<Axis, List<String>> = mapOf(
    Axis.FISICO to listOf("Caminar 30 minutos", "Tomar 2 litros de agua", "Dormir 7 horas"),
    Axis.MENTAL to listOf("Leer 20 minutos", "25 minutos sin celular", "Meditar 5 minutos"),
    Axis.SOCIAL to listOf("Llamar a alguien que quiero", "Comer sin celular con mi gente", "Escribirle a un amigo"),
    Axis.PROFESIONAL to listOf("1 hora de trabajo profundo", "Aprender algo nuevo", "Cerrar mi pendiente más importante"),
    Axis.FINANCIERO to listOf("Registrar mis gastos", "Ahorrar algo hoy", "Cero compras impulsivas"),
    Axis.ESPIRITUAL to listOf("Agradecer 3 cosas", "10 minutos de silencio", "Escribir en mi diario"),
)

/** Mis 6 ejes: la checklist de hábitos diarios de cada eje. El % del eje es lo palomeado hoy. */
class AxesViewModel : ViewModel() {
    var selectedAxis by mutableStateOf<Axis?>(null)
        private set
    var newHabit by mutableStateOf("")
    var editing by mutableStateOf(false)
    /** Hábito que se está guardando (para mostrar el indicador en su fila). */
    var busy by mutableStateOf<String?>(null)
        private set

    fun open(axis: Axis) {
        newHabit = ""
        editing = false
        selectedAxis = axis
    }

    fun close() {
        selectedAxis = null
    }

    fun toggle(habit: Habit, done: Boolean) {
        val axis = selectedAxis ?: return
        val uid = Session.current.uid ?: return
        if (busy != null) return
        busy = habit.id
        viewModelScope.launch {
            try {
                Users.toggleHabit(uid, axis, habit, done)
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                busy = null
            }
        }
    }

    fun add(text: String = newHabit) {
        val axis = selectedAxis ?: return
        val uid = Session.current.uid ?: return
        val current = Session.current.profile?.habits(axis).orEmpty()
        busy = "nuevo"
        viewModelScope.launch {
            try {
                Users.addHabit(uid, axis, text, current)
                newHabit = ""
            } catch (e: Exception) {
                Alerts.show("No se pudo agregar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                busy = null
            }
        }
    }

    fun remove(habit: Habit) {
        val axis = selectedAxis ?: return
        val uid = Session.current.uid ?: return
        val current = Session.current.profile?.habits(axis).orEmpty()
        Alerts.confirm("Quitar hábito", "¿Quitar \"${habit.texto}\" de ${axis.label}?", "Quitar") {
            viewModelScope.launch {
                runCatching { Users.removeHabit(uid, axis, habit.id, current) }
                    .onFailure { Alerts.show("No se pudo quitar", it.message ?: "Inténtalo de nuevo.") }
            }
        }
    }
}
