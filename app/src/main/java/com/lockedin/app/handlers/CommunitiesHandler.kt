package com.lockedin.app.handlers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.db.listen
import com.lockedin.app.models.Axis
import com.lockedin.app.models.COMMUNITIES
import com.lockedin.app.models.Communities
import com.lockedin.app.models.Community
import com.lockedin.app.models.ES_MX
import com.lockedin.app.models.FeedPost
import com.lockedin.app.models.Posts
import com.lockedin.app.models.Users
import com.lockedin.app.models.postFrom
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Comunidades: mis comunidades, descubrir y el feed de cada una. */
class CommunitiesViewModel : ViewModel() {
    var search by mutableStateOf("")
    var selectedAxis by mutableStateOf<Axis?>(null)
    var selectedId by mutableStateOf<String?>(null)
        private set
    var busyId by mutableStateOf<String?>(null)
        private set

    /** Conteo del servidor y mi membresía en ese momento (la copia pública tarda en actualizarse). */
    private var fetchedCounts by mutableStateOf<Map<String, Int>?>(null)
    private var fetchedMembership: List<String> = emptyList()

    var feedPosts by mutableStateOf<List<FeedPost>?>(null)
        private set
    val likes = LikedPosts(viewModelScope)
    private var feedJob: Job? = null

    init {
        viewModelScope.launch {
            runCatching { Communities.memberCounts() }.onSuccess {
                fetchedMembership = Session.current.profile?.comunidades.orEmpty()
                fetchedCounts = it
            }
        }
    }

    /** Miembros reales, ajustados con mis propios cambios desde que se contaron. */
    fun membersOf(id: String, myCommunities: List<String>): Int? {
        val count = fetchedCounts?.get(id) ?: return null
        val before = if (id in fetchedMembership) 1 else 0
        val now = if (id in myCommunities) 1 else 0
        return maxOf(0, count - before + now)
    }

    fun matches(community: Community): Boolean {
        val query = search.trim().lowercase(ES_MX)
        val text = "${community.name} ${community.hashtag} ${community.description} ${community.axis.label}".lowercase(ES_MX)
        return (query.isEmpty() || text.contains(query)) && (selectedAxis == null || community.axis == selectedAxis)
    }

    fun joined(myCommunities: List<String>) = COMMUNITIES.filter { it.id in myCommunities }

    /** Descubrir: las que no sigo, las más grandes primero. */
    fun discover(myCommunities: List<String>) = COMMUNITIES
        .filter { it.id !in myCommunities && matches(it) }
        .sortedByDescending { membersOf(it.id, myCommunities) ?: 0 }

    fun toggleJoin(community: Community) {
        val uid = Session.current.uid ?: return
        if (busyId != null) return
        val isMember = community.id in Session.current.profile?.comunidades.orEmpty()
        busyId = community.id
        viewModelScope.launch {
            try {
                Users.toggleCommunity(uid, community.id, isMember)
            } catch (e: Exception) {
                Alerts.show("No se pudo actualizar", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                busyId = null
            }
        }
    }

    fun open(id: String?) {
        selectedId = id
        feedJob?.cancel()
        feedPosts = null
        if (id == null) return
        feedJob = viewModelScope.launch {
            Posts.byCommunity(id).listen()
                .map { snapshot -> snapshot.documents.map(::postFrom).sortedByDescending { it.createdAtMs } }
                .catch { emit(emptyList()) }
                .collect {
                    feedPosts = it
                    likes.refresh(it)
                }
        }
    }
}
