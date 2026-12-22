package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.db.remote.Query
import com.lockedin.app.auth.Session
import com.lockedin.app.db.Db
import com.lockedin.app.db.fields
import com.lockedin.app.db.listen
import com.lockedin.app.models.FeedPost
import com.lockedin.app.models.Posts
import com.lockedin.app.models.PublicProfile
import com.lockedin.app.models.Visibility
import com.lockedin.app.models.postFrom
import com.lockedin.app.models.mapPublicProfile
import com.lockedin.app.models.normalizeSearch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Personas: ranking de los 100 perfiles con más puntos; la búsqueda filtra sobre esa lista. */
class PeopleViewModel : ViewModel() {
    var people by mutableStateOf<List<PublicProfile>?>(null)
        private set
    var search by mutableStateOf("")
    var busyUid by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            Db.profiles().orderBy("puntos", Query.Direction.DESCENDING).limit(100).listen()
                .map { snapshot -> snapshot.documents.map { mapPublicProfile(it.id, it.fields()) } }
                .catch { emit(emptyList()) }
                .collect { people = it }
        }
    }

    fun visible(blocked: List<String>): List<PublicProfile> {
        val term = normalizeSearch(search)
        val list = people.orEmpty().filter { it.uid !in blocked }
        return if (term.isEmpty()) list else list.filter { normalizeSearch(it.nombre).contains(term) }
    }

    fun follow(uid: String) {
        if (busyUid != null) return
        busyUid = uid
        viewModelScope.toggleFollow(uid) { busyUid = null }
    }
}

/** Perfil público de otra persona. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserProfileViewModel(private val uid: String) : ViewModel() {
    var profile by mutableStateOf<PublicProfile?>(null)
        private set
    var missing by mutableStateOf(false)
        private set
    var followers by mutableStateOf(0)
        private set
    private var publicPosts by mutableStateOf<List<FeedPost>>(emptyList())
    private var friendPosts by mutableStateOf<List<FeedPost>>(emptyList())
    var busyFollow by mutableStateOf(false)
        private set
    val likes = LikedPosts(viewModelScope)

    init {
        viewModelScope.launch {
            Db.profiles().document(uid).listen()
                .catch { missing = true }
                .collect { snapshot ->
                    profile = if (snapshot.exists()) mapPublicProfile(snapshot.id, snapshot.fields()) else null
                    missing = !snapshot.exists()
                }
        }
        viewModelScope.launch {
            Db.userCol(uid, "followers").listen().catch { }.collect { followers = it.size() }
        }
        // Posts públicos siempre; los de "Amigos" solo si lo sigo (así lo exigen las reglas).
        viewModelScope.launch {
            Posts.byAuthor(uid, Visibility.PUBLICO).listen()
                .map { snapshot -> snapshot.documents.map(::postFrom) }
                .catch { emit(emptyList()) }
                .collect {
                    publicPosts = it
                    likes.refresh(posts(isFollowing()))
                }
        }
        viewModelScope.launch {
            Session.state.map { uid in it.following }.distinctUntilChanged().flatMapLatest { following ->
                if (!following) flowOf(emptyList())
                else Posts.byAuthor(uid, Visibility.AMIGOS).listen()
                    .map { snapshot -> snapshot.documents.map(::postFrom) }
                    .catch { emit(emptyList()) }
            }.collect {
                friendPosts = it
                likes.refresh(posts(isFollowing()))
            }
        }
    }

    private fun isFollowing() = uid in Session.current.following

    fun posts(isFollowing: Boolean): List<FeedPost> =
        (publicPosts + if (isFollowing) friendPosts else emptyList()).sortedByDescending { it.createdAtMs }

    fun follow() {
        if (busyFollow) return
        busyFollow = true
        viewModelScope.toggleFollow(uid) { busyFollow = false }
    }
}
