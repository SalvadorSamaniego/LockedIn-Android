package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Users
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.launch

/** Mis 6 ejes: registrar un avance en un eje. */
class AxesViewModel : ViewModel() {
    var selectedAxis by mutableStateOf<Axis?>(null)
        private set
    var description by mutableStateOf("")
    var saving by mutableStateOf(false)
        private set

    fun open(axis: Axis) {
        description = ""
        selectedAxis = axis
    }

    fun close() {
        selectedAxis = null
    }

    fun save() {
        val axis = selectedAxis
        if (axis == null || description.isBlank()) {
            Alerts.show("Describe tu avance", "Escribe qué hiciste para registrar el progreso.")
            return
        }
        val uid = Session.current.uid ?: return
        saving = true
        viewModelScope.launch {
            try {
                val nextPct = Users.recordAxisProgress(uid, axis, description)
                description = ""
                selectedAxis = null
                Alerts.show("Avance registrado", "${axis.label} ahora está en $nextPct%.")
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                saving = false
            }
        }
    }
}
