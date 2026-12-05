package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.db.fields
import com.lockedin.app.db.listen
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Goal
import com.lockedin.app.models.GoalVisibility
import com.lockedin.app.models.Goals
import com.lockedin.app.models.Users
import com.lockedin.app.models.dateAfter
import com.lockedin.app.models.dateInputValue
import com.lockedin.app.models.mapGoal
import com.lockedin.app.models.parseFutureDate
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class GoalTab(val label: String) { ACTIVAS("Activas"), COMPLETADAS("Completadas"), PRIVADAS("Privadas") }

/** Metas con pasos intermedios. */
class GoalsViewModel : ViewModel() {
    var goals by mutableStateOf<List<Goal>>(emptyList())
        private set
    var selectedTab by mutableStateOf(GoalTab.ACTIVAS)
    var confettiVisible by mutableStateOf(false)
        private set
    private var confettiJob: Job? = null

    // Formulario de "Nueva meta"
    var createOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var axis by mutableStateOf<Axis?>(null)
    var deadline by mutableStateOf(dateInputValue(dateAfter(30)))
    var stepsInput by mutableStateOf("")
    var visibility by mutableStateOf(GoalVisibility.PUBLICA)

    init {
        Session.current.uid?.let { uid ->
            viewModelScope.launch {
                Goals.mine(uid).listen().catch { }.collect { snapshot ->
                    goals = snapshot.documents.map { mapGoal(it.id, it.fields()) }
                }
            }
        }
    }

    val visibleGoals: List<Goal>
        get() = goals.filter { goal ->
            when (selectedTab) {
                GoalTab.COMPLETADAS -> goal.completed
                GoalTab.PRIVADAS -> goal.visibility == GoalVisibility.PRIVADA
                GoalTab.ACTIVAS -> !goal.completed && goal.visibility == GoalVisibility.PUBLICA
            }
        }

    fun toggleStep(goalId: String, stepId: String) {
        val uid = Session.current.uid ?: return
        val goal = goals.firstOrNull { it.id == goalId } ?: return
        val target = goal.steps.firstOrNull { it.id == stepId } ?: return
        val completing = !target.done
        val steps = goal.steps.map { if (it.id == stepId) it.copy(done = !it.done) else it }
        // Optimista: se ve marcado al instante, Firestore confirma después.
        goals = goals.map { if (it.id == goalId) it.copy(steps = steps) else it }
        viewModelScope.launch {
            runCatching { Goals.saveSteps(uid, goalId, steps) }
                .onFailure { Alerts.show("No se pudo guardar", "Revisa tu conexión e inténtalo de nuevo.") }
        }
        if (completing) {
            confettiJob?.cancel()
            confettiVisible = true
            confettiJob = viewModelScope.launch {
                delay(1500)
                confettiVisible = false
            }
            viewModelScope.launch {
                runCatching { Users.awardPoints(uid, "goal-step-$goalId-$stepId", 5, "completar-paso-meta") }
                    .onFailure { Alerts.show("Avance guardado", "El paso se marcó, pero no pudimos sincronizar tus puntos.") }
            }
        }
    }

    fun closeForm() {
        createOpen = false
        name = ""
        axis = null
        deadline = dateInputValue(dateAfter(30))
        stepsInput = ""
        visibility = GoalVisibility.PUBLICA
    }

    fun create() {
        val parsed = parseFutureDate(deadline)
        val steps = stepsInput.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val selectedAxis = axis
        if (name.isBlank() || selectedAxis == null || parsed == null || steps.isEmpty()) {
            Alerts.show("Completa tu meta", "Añade un nombre, eje, fecha futura válida y al menos un paso.")
            return
        }
        val uid = Session.current.uid
        if (uid == null) {
            Alerts.show("Sesión requerida", "Inicia sesión para crear una meta.")
            return
        }
        val chosen = visibility
        viewModelScope.launch {
            try {
                Goals.create(uid, name, selectedAxis, parsed, chosen, steps)
                selectedTab = if (chosen == GoalVisibility.PRIVADA) GoalTab.PRIVADAS else GoalTab.ACTIVAS
                closeForm()
            } catch (e: Exception) {
                Alerts.show("No se pudo crear", "Revisa tu conexión e inténtalo de nuevo.")
            }
        }
    }
}
