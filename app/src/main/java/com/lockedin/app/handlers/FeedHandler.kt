package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.db.remote.FirebaseFirestoreException
import com.lockedin.app.auth.Session
import com.lockedin.app.db.Db
import com.lockedin.app.db.listen
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Comment
import com.lockedin.app.models.FeedPost
import com.lockedin.app.models.Posts
import com.lockedin.app.models.Users
import com.lockedin.app.models.Visibility
import com.lockedin.app.models.dayKey
import com.lockedin.app.models.mapComment
import com.lockedin.app.models.postFrom
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

enum class FeedMode(val label: String) { INICIO("Inicio"), SIGUIENDO("Siguiendo"), DESCUBRIR("Descubrir") }

/** El reto del día sale del eje más bajo entre los que la persona eligió enfocar. */
fun dailyAxisFor(profile: com.lockedin.app.models.UserProfile?): Axis {
    val focus = Axis.entries.filter { it.label in profile?.ejesFoco.orEmpty() }
    val pool = focus.ifEmpty { Axis.entries }
    return pool.minBy { profile?.pct(it) ?: 0 }
}

data class DailyChallenge(val title: String, val detail: String)

val DAILY = mapOf(
    Axis.FISICO to DailyChallenge("Activa tu cuerpo", "Haz 20 minutos de movimiento hoy."),
    Axis.MENTAL to DailyChallenge("Entrena tu enfoque", "Reserva 25 minutos sin distracciones."),
    Axis.SOCIAL to DailyChallenge("Conecta con alguien", "Ten una conversación presente y sin prisa."),
    Axis.PROFESIONAL to DailyChallenge("Da un paso profesional", "Avanza 30 minutos en una tarea importante."),
    Axis.FINANCIERO to DailyChallenge("Cuida tu futuro", "Registra un gasto o aparta un ahorro."),
    Axis.ESPIRITUAL to DailyChallenge("Haz espacio para ti", "Tómate 10 minutos para respirar y reflexionar."),
)

/** Inicio: feed combinado, reto del día y anillos de los 6 ejes. */
class HomeViewModel : ViewModel() {
    var feedMode by mutableStateOf(FeedMode.INICIO)
    var posts by mutableStateOf<List<FeedPost>>(emptyList())
        private set
    var loadingFeed by mutableStateOf(true)
        private set
    var feedError by mutableStateOf("")
        private set
    var savingDaily by mutableStateOf(false)
        private set
    val likes = LikedPosts(viewModelScope)

    init {
        val uid = Session.current.uid
        if (uid != null) observeFeed(uid)
    }

    /**
     * El feed junta posts públicos, mis posts (cualquier visibilidad) y los posts "Amigos" de quienes sigo.
     * Cada consulta debe coincidir con firestore.rules: las reglas no filtran, rechazan la consulta completa.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeFeed(uid: String) {
        val publicPosts = Posts.publicQuery().listen()
            .map { snapshot -> snapshot.documents.map(::postFrom) }
            .onEach {
                feedError = ""
                loadingFeed = false
            }
            .catch {
                feedError = "No se pudo cargar el feed. Revisa la conexión y las reglas de Firestore."
                loadingFeed = false
                emit(emptyList())
            }
        val minePosts = Posts.byAuthor(uid).listen()
            .map { snapshot -> snapshot.documents.map(::postFrom) }
            .catch { emit(emptyList()) }
        val friendPosts = Session.state.map { it.following }.distinctUntilChanged().flatMapLatest { following ->
            if (following.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(following.map { friend ->
                    Posts.byAuthor(friend, Visibility.AMIGOS).listen()
                        .map { snapshot -> snapshot.documents.map(::postFrom) }
                        .catch { emit(emptyList()) }
                }) { lists -> lists.flatMap { it } }
            }
        }

        viewModelScope.launch {
            combine(publicPosts, minePosts, friendPosts) { a, b, c -> (a + b + c).associateBy { it.id }.values.sortedByDescending { it.createdAtMs } }
                .collect { merged ->
                    posts = merged
                    likes.refresh(merged)
                }
        }
    }

    fun visiblePosts(myUid: String?, following: List<String>, blocked: List<String>): List<FeedPost> {
        val unblocked = posts.filter { it.authorUid !in blocked }
        return when (feedMode) {
            FeedMode.SIGUIENDO -> unblocked.filter { it.authorUid in following || it.authorUid == myUid }
            FeedMode.DESCUBRIR -> unblocked
                .filter { it.authorUid !in following && it.authorUid != myUid }
                .sortedByDescending { it.likes + it.comments }
            FeedMode.INICIO -> unblocked
        }
    }

    fun dailyAxis(): Axis = dailyAxisFor(Session.current.profile)

    fun completeDaily() {
        val state = Session.current
        val uid = state.uid ?: return
        if (state.profile?.retoDelDia == dayKey() || savingDaily) return
        val axis = dailyAxis()
        savingDaily = true
        viewModelScope.launch {
            try {
                Users.recordAxisProgress(uid, axis, "Reto del día: ${DAILY.getValue(axis).title}", dailyChallenge = true)
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", e.message.orEmpty())
            } finally {
                savingDaily = false
            }
        }
    }
}

/** Detalle de un logro con sus comentarios. */
class PostDetailViewModel(private val postId: String) : ViewModel() {
    var post by mutableStateOf<FeedPost?>(null)
        private set
    var missing by mutableStateOf(false)
        private set
    var liked by mutableStateOf(false)
        private set
    var comments by mutableStateOf<List<Comment>>(emptyList())
        private set
    var text by mutableStateOf("")
    var sending by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            Db.posts().document(postId).listen()
                .catch { missing = true }
                .collect { snapshot ->
                    if (!snapshot.exists()) missing = true else post = postFrom(snapshot)
                }
        }
        viewModelScope.launch {
            Posts.comments(postId).listen()
                .catch { }
                .collect { snapshot -> comments = snapshot.documents.map(::mapComment) }
        }
        Session.current.uid?.let { uid ->
            viewModelScope.launch { runCatching { Posts.isLiked(uid, postId) }.onSuccess { liked = it } }
        }
    }

    fun send() {
        val actor = Session.current.actor ?: return
        if (text.isBlank() || sending) return
        sending = true
        viewModelScope.launch {
            try {
                Posts.addComment(postId, actor, text)
                text = ""
            } catch (e: Exception) {
                val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                Alerts.show("No se pudo comentar", if (denied) "No puedes comentar en esta publicación." else e.message.orEmpty())
            } finally {
                sending = false
            }
        }
    }

    fun deleteComment(commentId: String) {
        val uid = Session.current.uid ?: return
        viewModelScope.launch {
            runCatching { Posts.deleteComment(postId, commentId, uid) }.onFailure { Alerts.show("No se pudo eliminar") }
        }
    }

    fun toggleLike() {
        val actor = Session.current.actor ?: return
        if (post == null) return
        liked = !liked
        viewModelScope.launch {
            runCatching { Posts.toggleLike(postId, actor) }.onFailure { liked = !liked }
        }
    }
}
