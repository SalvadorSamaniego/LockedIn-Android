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
import com.lockedin.app.models.CHALLENGE_TEMPLATES
import com.lockedin.app.models.ChallengeInfo
import com.lockedin.app.models.ChallengeVisibility
import com.lockedin.app.models.Challenges
import com.lockedin.app.models.MyChallenge
import com.lockedin.app.models.Participant
import com.lockedin.app.models.PublicChallenge
import com.lockedin.app.models.Users
import com.lockedin.app.models.dayKey
import com.lockedin.app.models.makeHashtag
import com.lockedin.app.models.mapMyChallenge
import com.lockedin.app.models.mapParticipant
import com.lockedin.app.models.mapPublicChallenge
import com.lockedin.app.templates.components.Achievement
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private val MILESTONES = setOf(7, 14, 21, 30, 60, 90)

/** Tarjeta para compartir el avance de un reto. */
fun challengeAchievement(challenge: MyChallenge, day: Int, name: String?): Achievement {
    val completed = day >= challenge.durationDays
    return Achievement(
        kicker = if (completed) "RETO COMPLETADO" else "DÍA $day DE ${challenge.durationDays}",
        big = "$day",
        bigLabel = when {
            day == 1 -> "día cumplido"
            completed -> "días, sin fallar"
            else -> "días cumplidos"
        },
        title = challenge.name,
        hashtag = challenge.hashtag,
        name = name.orEmpty(),
    )
}

/** Check-in compartido por la tarjeta y el detalle del reto (antes useCheckIn). */
class CheckInController(private val scope: CoroutineScope) {
    var busyId by mutableStateOf<String?>(null)
        private set
    var achievement by mutableStateOf<Achievement?>(null)

    fun checkIn(challenge: MyChallenge) {
        val state = Session.current
        val uid = state.uid ?: return
        if (busyId != null) return
        busyId = challenge.id
        scope.launch {
            try {
                val result = Challenges.checkIn(uid, challenge.id)
                if (result.already) return@launch
                // El check-in también cuenta como avance en el eje (racha global y puntos).
                runCatching { Users.recordAxisProgress(uid, challenge.axis, "Reto ${challenge.hashtag.ifEmpty { challenge.name }}: día ${result.day}") }
                val actor = state.actor
                if (challenge.shared && actor != null) launch { runCatching { Challenges.notifyPassed(actor, challenge, result.day) } }
                if (result.completed) runCatching { Users.awardPoints(uid, "challenge-complete-${challenge.id}", 20, "completar-reto") }
                if (result.completed || result.day in MILESTONES) achievement = challengeAchievement(challenge, result.day, actor?.name)
            } catch (e: Exception) {
                Alerts.show("No se pudo registrar", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                busyId = null
            }
        }
    }
}

enum class RetosMode { ALL, ACTIVE, POPULAR }

/** Mis retos, retos populares y creación de retos. */
class ChallengesViewModel : ViewModel() {
    var myChallenges by mutableStateOf<List<MyChallenge>>(emptyList())
        private set
    var loadedMine by mutableStateOf(false)
        private set
    var publicChallenges by mutableStateOf<List<PublicChallenge>>(emptyList())
        private set
    var joiningId by mutableStateOf<String?>(null)
        private set
    val checkIns = CheckInController(viewModelScope)

    // Formulario de "Crear reto"
    var createOpen by mutableStateOf(false)
    var name by mutableStateOf("")
    var axis by mutableStateOf<Axis?>(null)
    var duration by mutableStateOf(30)
    var description by mutableStateOf("")
    var privacy by mutableStateOf(ChallengeVisibility.PUBLICO)
    var creating by mutableStateOf(false)
        private set

    init {
        Session.current.uid?.let { uid ->
            viewModelScope.launch {
                Challenges.mine(uid).listen().catch { }.collect { snapshot ->
                    myChallenges = snapshot.documents.map { mapMyChallenge(it.id, it.fields()) }
                    loadedMine = true
                }
            }
        }
        viewModelScope.launch {
            Challenges.popular().listen().catch { publicChallenges = emptyList() }.collect { snapshot ->
                publicChallenges = snapshot.documents.map { mapPublicChallenge(it.id, it.fields()) }
            }
        }
    }

    /** Pendientes de hoy primero; los terminados al final. */
    val mine: List<MyChallenge>
        get() = myChallenges.sortedBy { c -> if (c.finished) 2 else if (c.doneToday) 1 else 0 }

    val pendingToday: Int get() = myChallenges.count { !it.doneToday && !it.finished }

    /** Retos públicos reales + plantillas que nadie ha empezado todavía. */
    val popular: List<PublicChallenge>
        get() = publicChallenges + CHALLENGE_TEMPLATES
            .filter { (id, _) -> publicChallenges.none { it.id == id } }
            .map { (id, info) -> PublicChallenge(id, info, participantCount = 0, creatorName = "Locked In", template = true) }

    /** Sin retos propios, la pestaña "Retos" también muestra los populares para poder empezar. */
    fun showPopular(mode: RetosMode) = mode != RetosMode.ACTIVE || (loadedMine && myChallenges.isEmpty())

    fun join(challenge: PublicChallenge) {
        val actor = Session.current.actor ?: return
        if (joiningId != null) return
        joiningId = challenge.id
        viewModelScope.launch {
            try {
                Challenges.join(actor, challenge.id)
            } catch (e: Exception) {
                Alerts.show("No se pudo unir", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                joiningId = null
            }
        }
    }

    fun create(onCreatedPublic: (String) -> Unit) {
        val selectedAxis = axis
        if (name.isBlank() || selectedAxis == null) {
            Alerts.show("Completa tu reto", "Añade un nombre y selecciona un eje.")
            return
        }
        val actor = Session.current.actor
        if (actor == null) {
            Alerts.show("Sesión requerida", "Inicia sesión para crear un reto.")
            return
        }
        creating = true
        val visibility = privacy
        viewModelScope.launch {
            try {
                val id = Challenges.create(
                    actor,
                    ChallengeInfo(name.trim(), makeHashtag(name), selectedAxis, description.trim(), duration),
                    visibility,
                )
                name = ""
                description = ""
                axis = null
                duration = 30
                privacy = ChallengeVisibility.PUBLICO
                createOpen = false
                if (visibility == ChallengeVisibility.PUBLICO) onCreatedPublic(id)
            } catch (e: Exception) {
                Alerts.show("No se pudo crear", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                creating = false
            }
        }
    }
}

/** Detalle de un reto público con ranking. */
class ChallengeDetailViewModel(private val id: String) : ViewModel() {
    var challenge by mutableStateOf<PublicChallenge?>(null)
        private set
    var missing by mutableStateOf(false)
        private set
    var mine by mutableStateOf<MyChallenge?>(null)
        private set
    var participants by mutableStateOf<List<Participant>>(emptyList())
        private set
    var joining by mutableStateOf(false)
        private set
    val checkIns = CheckInController(viewModelScope)

    init {
        viewModelScope.launch {
            Challenges.doc(id).listen().catch { missing = true }.collect { snapshot ->
                challenge = if (snapshot.exists()) mapPublicChallenge(snapshot.id, snapshot.fields()) else null
                missing = !snapshot.exists()
            }
        }
        Session.current.uid?.let { uid ->
            viewModelScope.launch {
                Challenges.myChallenge(uid, id).listen().catch { mine = null }.collect { snapshot ->
                    mine = if (snapshot.exists()) mapMyChallenge(snapshot.id, snapshot.fields()) else null
                }
            }
        }
        viewModelScope.launch {
            Challenges.ranking(id).listen().catch { participants = emptyList() }.collect { snapshot ->
                participants = snapshot.documents.map { mapParticipant(it.id, it.fields()) }
            }
        }
    }

    fun doneToday(): Int = participants.count { it.lastCheckIn == dayKey() }

    fun join() {
        val actor = Session.current.actor ?: return
        if (joining) return
        joining = true
        viewModelScope.launch {
            try {
                Challenges.join(actor, id)
            } catch (e: Exception) {
                Alerts.show("No se pudo unir", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                joining = false
            }
        }
    }

    fun leave(onLeft: () -> Unit) {
        val uid = Session.current.uid ?: return
        val current = mine ?: return
        Alerts.confirm("Salir del reto", "Perderás tu avance y tu lugar en el ranking.", "Salir") {
            viewModelScope.launch {
                try {
                    Challenges.leave(uid, id, current.shared)
                    onLeft()
                } catch (e: Exception) {
                    Alerts.show("No se pudo salir", "Inténtalo de nuevo.")
                }
            }
        }
    }
}
