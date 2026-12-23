package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.db.remote.QuerySnapshot
import com.lockedin.app.auth.Session
import com.lockedin.app.db.Db
import com.lockedin.app.db.fields
import com.lockedin.app.db.int
import com.lockedin.app.db.listen
import com.lockedin.app.db.millis
import com.lockedin.app.db.str
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Challenges
import com.lockedin.app.models.Goals
import com.lockedin.app.models.Posts
import com.lockedin.app.models.Users
import com.lockedin.app.models.mapGoal
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ProfileListItem(val id: String, val ico: String, val eje: String, val txt: String, val meta: String)

enum class ProfileTab { Logros, Retos, Metas }

/** Cuántas actividades hubo cada día del mes actual. */
private fun dayCounts(snapshot: QuerySnapshot): Map<Int, Int> {
    val now = LocalDate.now()
    val counts = mutableMapOf<Int, Int>()
    snapshot.documents.forEach { doc ->
        val ms = doc.fields().millis("createdAt") ?: return@forEach
        val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
        if (date.year == now.year && date.month == now.month) counts[date.dayOfMonth] = (counts[date.dayOfMonth] ?: 0) + 1
    }
    return counts
}

/** Mi perfil: estadísticas, insignias, calendario de actividad y edición. */
class ProfileViewModel : ViewModel() {
    var myPosts by mutableStateOf<List<ProfileListItem>>(emptyList())
        private set
    /** Mis publicaciones completas para la cuadrícula del perfil (la más reciente primero). */
    var gridPosts by mutableStateOf<List<com.lockedin.app.models.FeedPost>>(emptyList())
        private set
    var goals by mutableStateOf<List<ProfileListItem>>(emptyList())
        private set
    var goalsDone by mutableStateOf(0)
        private set
    var challenges by mutableStateOf<List<ProfileListItem>>(emptyList())
        private set
    var challengesDone by mutableStateOf(0)
        private set
    var followers by mutableStateOf(0)
        private set
    var vista by mutableStateOf(ProfileTab.Logros)
    private var postActivity by mutableStateOf<Map<Int, Int>>(emptyMap())
    private var axisActivity by mutableStateOf<Map<Int, Int>>(emptyMap())

    // Edición
    var editando by mutableStateOf(false)
        private set
    var guardando by mutableStateOf(false)
        private set
    var nombre by mutableStateOf("")
    var bio by mutableStateOf("")
    var proposito by mutableStateOf("")
    /** 0 = automático; 1 a 5 = color elegido (ver AVATAR_COLORS). */
    var avatarColor by mutableStateOf(0)

    val activityCounts: Map<Int, Int>
        get() = (postActivity.keys + axisActivity.keys).associateWith { (postActivity[it] ?: 0) + (axisActivity[it] ?: 0) }

    init {
        Session.current.uid?.let(::observe)
    }

    private fun observe(uid: String) {
        viewModelScope.launch {
            Posts.byAuthor(uid).listen().catch { }.collect { snapshot ->
                postActivity = dayCounts(snapshot)
                gridPosts = snapshot.documents.map { com.lockedin.app.models.mapPost(it.id, it.fields()) }.sortedByDescending { it.createdAtMs }
                myPosts = snapshot.documents
                    .sortedByDescending { it.fields().millis("createdAt") ?: System.currentTimeMillis() }
                    .map { d ->
                        val data = d.fields()
                        ProfileListItem(d.id, Axis.of(data.str("eje")).ico, data.str("eje"), data.str("text"), "♥ ${data.int("likes")}")
                    }
            }
        }
        viewModelScope.launch {
            Goals.mine(uid).listen().catch { }.collect { snapshot ->
                val list = snapshot.documents.map { mapGoal(it.id, it.fields()) }
                goalsDone = list.count { it.steps.isNotEmpty() && it.completed }
                goals = list.map { ProfileListItem(it.id, it.axis.ico, it.axis.label, it.name, "${it.doneSteps}/${it.steps.size}") }
            }
        }
        viewModelScope.launch {
            Challenges.mine(uid).listen().catch { }.collect { snapshot ->
                var done = 0
                challenges = snapshot.documents.map { d ->
                    val data = d.fields()
                    val progress = data.int("progress")
                    if (progress >= 100) done += 1
                    val hashtag = data.str("hashtag")
                    ProfileListItem(
                        d.id,
                        "⚡",
                        if (progress >= 100) "Reto completado" else "Reto activo",
                        (if (hashtag.isNotEmpty()) "$hashtag · " else "") + data.str("name"),
                        "$progress%",
                    )
                }
                challengesDone = done
            }
        }
        viewModelScope.launch {
            Db.userCol(uid, "followers").listen().catch { }.collect { followers = it.size() }
        }
        viewModelScope.launch {
            Db.userCol(uid, "axisEntries").listen().catch { }.collect { axisActivity = dayCounts(it) }
        }
    }

    fun startEditing() {
        val state = Session.current
        nombre = state.profile?.nombre?.ifEmpty { null } ?: state.user?.displayName.orEmpty()
        bio = state.profile?.bio.orEmpty()
        proposito = state.profile?.proposito.orEmpty()
        avatarColor = state.profile?.avatarColor ?: 0
        editando = true
    }

    fun cancelEditing() {
        editando = false
    }

    fun save() {
        val uid = Session.current.uid ?: return
        guardando = true
        viewModelScope.launch {
            try {
                Users.updateProfileInfo(uid, nombre = nombre, bio = bio, proposito = proposito, avatarColor = avatarColor)
                Alerts.toast("Perfil actualizado")
                editando = false
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                guardando = false
            }
        }
    }
}
