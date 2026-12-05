package com.lockedin.app.handlers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.lockedin.app.auth.Session
import com.lockedin.app.models.Comment
import com.lockedin.app.models.FeedPost
import com.lockedin.app.models.Moderation
import com.lockedin.app.models.Posts
import com.lockedin.app.models.REPORT_REASONS
import com.lockedin.app.models.ReportType
import com.lockedin.app.models.Target
import com.lockedin.app.models.Users
import com.lockedin.app.templates.components.Alerts
import com.lockedin.app.templates.components.Sheet
import com.lockedin.app.templates.components.SheetOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Qué posts de la lista tienen mi like, con un toggle optimista (antes useLikedPosts). */
class LikedPosts(private val scope: CoroutineScope) {
    var liked by mutableStateOf<Set<String>>(emptySet())
        private set
    private var lastKey = ""
    private var job: Job? = null

    fun refresh(posts: List<FeedPost>) {
        val uid = Session.current.uid ?: return
        val key = posts.joinToString(",") { it.id }
        if (key == lastKey || key.isEmpty()) return
        lastKey = key
        job?.cancel()
        job = scope.launch {
            runCatching { Posts.likedIds(uid, posts.map { it.id }) }.onSuccess { liked = it }
        }
    }

    fun toggle(post: FeedPost) {
        val actor = Session.current.actor ?: return
        val wasLiked = post.id in liked
        liked = if (wasLiked) liked - post.id else liked + post.id
        scope.launch {
            try {
                Posts.toggleLike(post.id, actor)
            } catch (e: Exception) {
                liked = if (wasLiked) liked + post.id else liked - post.id
                Alerts.show("No se pudo actualizar el like", "Inténtalo de nuevo.")
            }
        }
    }
}

/** Seguir / dejar de seguir con aviso si falla. */
fun CoroutineScope.toggleFollow(targetUid: String, onDone: () -> Unit = {}) {
    val state = Session.current
    val actor = state.actor ?: return
    launch {
        try {
            Users.toggleFollow(actor, targetUid, targetUid in state.following)
        } catch (e: Exception) {
            Alerts.show("No se pudo seguir", "Inténtalo de nuevo.")
        } finally {
            onDone()
        }
    }
}

/**
 * Menús de "⋯" para publicaciones, comentarios y perfiles: reportar, bloquear y borrar lo mío
 * (antes useModeration). La pantalla dibuja `ActionSheet(moderation.sheet, moderation::close)`.
 */
class ModerationController(private val scope: CoroutineScope) {
    var sheet by mutableStateOf<Sheet?>(null)
        private set

    fun close() {
        sheet = null
    }

    private fun notify(title: String, message: String) {
        sheet = Sheet(title, message, listOf(SheetOption("Listo") {}))
    }

    private fun askReason(type: ReportType, target: Target, preview: String = "", postId: String = "", commentId: String = "") {
        sheet = Sheet(
            title = "¿Por qué lo reportas?",
            message = "Tu reporte es anónimo para la otra persona.",
            options = REPORT_REASONS.map { reason ->
                SheetOption(reason) {
                    val uid = Session.current.uid
                    if (uid != null) scope.launch {
                        try {
                            Moderation.report(uid, type, target.uid, reason, preview, postId, commentId)
                            notify("Gracias por avisarnos", "Revisaremos el reporte. Si no quieres ver más a ${target.nombre}, también puedes bloquearle.")
                        } catch (e: Exception) {
                            notify("No se pudo enviar", "Revisa tu conexión e inténtalo de nuevo.")
                        }
                    }
                }
            },
        )
    }

    private fun confirmBlock(target: Target) {
        Alerts.confirm(
            "Bloquear a ${target.nombre}",
            "No verás su contenido, dejarán de seguirse y no podrá comentarte, seguirte ni enviarte avisos.",
            "Bloquear",
        ) {
            val uid = Session.current.uid
            if (uid != null) scope.launch {
                try {
                    Moderation.block(uid, target)
                    notify("Bloqueo hecho", "${target.nombre} ya no aparecerá en tu Locked In. Puedes desbloquearle en Ajustes.")
                } catch (e: Exception) {
                    notify("No se pudo bloquear", "Revisa tu conexión e inténtalo de nuevo.")
                }
            }
        }
    }

    fun unblock(target: Target) {
        val uid = Session.current.uid ?: return
        scope.launch {
            runCatching { Moderation.unblock(uid, target.uid) }.onFailure { notify("No se pudo desbloquear", "Inténtalo de nuevo.") }
        }
    }

    fun openPostMenu(post: FeedPost, onDeleted: () -> Unit = {}) {
        val uid = Session.current.uid ?: return
        if (post.authorUid == uid) {
            sheet = Sheet(
                "Tu publicación",
                options = listOf(
                    SheetOption("Eliminar publicación", destructive = true) {
                        Alerts.confirm("Eliminar publicación", "Se borrará para siempre, con sus likes y comentarios.", "Eliminar") {
                            scope.launch {
                                try {
                                    Moderation.deleteMyPost(uid, post.id, post.imageUrl.isNotEmpty())
                                    onDeleted()
                                } catch (e: Exception) {
                                    notify("No se pudo eliminar", "Revisa tu conexión e inténtalo de nuevo.")
                                }
                            }
                        }
                    },
                ),
            )
            return
        }
        val target = Target(post.authorUid, post.user)
        sheet = Sheet(
            "Publicación de ${post.user}",
            options = listOf(
                SheetOption("Reportar publicación", destructive = true) { askReason(ReportType.POST, target, post.text, postId = post.id) },
                SheetOption("Bloquear a ${post.user}", destructive = true) { confirmBlock(target) },
            ),
        )
    }

    fun openCommentMenu(comment: Comment, postId: String, onDelete: () -> Unit) {
        val uid = Session.current.uid ?: return
        if (comment.authorUid == uid) {
            sheet = Sheet(
                "Tu comentario",
                options = listOf(
                    SheetOption("Eliminar comentario", destructive = true) {
                        Alerts.confirm("Eliminar comentario", "¿Seguro que quieres eliminarlo?", "Eliminar", onDelete)
                    },
                ),
            )
            return
        }
        val target = Target(comment.authorUid, comment.authorName)
        sheet = Sheet(
            "Comentario de ${comment.authorName}",
            options = listOf(
                SheetOption("Reportar comentario", destructive = true) {
                    askReason(ReportType.COMMENT, target, comment.text, postId = postId, commentId = comment.id)
                },
                SheetOption("Bloquear a ${comment.authorName}", destructive = true) { confirmBlock(target) },
            ),
        )
    }

    fun openUserMenu(target: Target) {
        val state = Session.current
        if (state.uid == null || target.uid == state.uid) return
        val isBlocked = target.uid in state.blocked
        sheet = Sheet(
            target.nombre,
            options = listOf(
                SheetOption("Reportar perfil", destructive = true) { askReason(ReportType.USER, target) },
                if (isBlocked) SheetOption("Desbloquear a ${target.nombre}") { unblock(target) }
                else SheetOption("Bloquear a ${target.nombre}", destructive = true) { confirmBlock(target) },
            ),
        )
    }
}

@Composable
fun rememberModeration(): ModerationController {
    val scope = rememberCoroutineScope()
    return remember { ModerationController(scope) }
}
