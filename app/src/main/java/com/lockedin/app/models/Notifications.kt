package com.lockedin.app.models

import com.lockedin.app.db.remote.DocumentReference
import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.Db
import com.lockedin.app.db.bool
import com.lockedin.app.db.millis
import com.lockedin.app.db.str
import kotlinx.coroutines.tasks.await

/** Quien hace la acción que genera la notificación. */
data class Actor(val uid: String, val name: String, val photoURL: String)

enum class NotificationType(val wire: String, val icon: String) {
    LIKE("like", "❤️"),
    COMMENT("comment", "💬"),
    FOLLOW("follow", "👤"),
    CHALLENGE_JOIN("challenge_join", "🏆"),
    CHALLENGE_PASS("challenge_pass", "⚡");

    companion object {
        fun of(wire: String): NotificationType = entries.firstOrNull { it.wire == wire } ?: FOLLOW
    }
}

data class AppNotification(
    val id: String,
    val type: NotificationType,
    val fromUid: String,
    val fromName: String,
    val fromPhotoURL: String,
    val postId: String,
    val challengeId: String,
    val preview: String,
    val createdAtMs: Long,
    val read: Boolean,
) {
    val message: String
        get() = when (type) {
            NotificationType.LIKE -> "$fromName le dio like a tu logro"
            NotificationType.COMMENT -> "$fromName comentó tu logro"
            NotificationType.CHALLENGE_JOIN -> "$fromName se unió a tu reto"
            NotificationType.CHALLENGE_PASS -> "$fromName te pasó en el ranking"
            NotificationType.FOLLOW -> "$fromName empezó a seguirte"
        }

    val detail: String
        get() = when (type) {
            NotificationType.COMMENT -> "“$preview”"
            NotificationType.LIKE -> preview
            NotificationType.CHALLENGE_PASS -> "$preview. Haz tu check-in para alcanzarlo."
            NotificationType.CHALLENGE_JOIN -> preview
            NotificationType.FOLLOW -> "Toca para ver su perfil."
        }
}

/** IDs fijos: si alguien quita el like o deja de seguir, sabemos qué notificación borrar. */
object NotificationIds {
    fun like(postId: String, fromUid: String) = "like-$postId-$fromUid"
    fun comment(commentId: String) = "comment-$commentId"
    fun follow(fromUid: String) = "follow-$fromUid"
    fun challengeJoin(challengeId: String, fromUid: String) = "cjoin-$challengeId-$fromUid"

    /** Una por persona y reto: si me vuelve a pasar, se reemplaza. */
    fun challengePass(challengeId: String, fromUid: String) = "cpass-$challengeId-$fromUid"
}

object Notifications {
    fun ref(toUid: String, notificationId: String): DocumentReference =
        Db.userCol(toUid, "notifications").document(notificationId)

    fun build(
        type: NotificationType,
        actor: Actor,
        postId: String = "",
        challengeId: String = "",
        preview: String = "",
    ): Map<String, Any> = mapOf(
        "type" to type.wire,
        "fromUid" to actor.uid,
        "fromName" to actor.name.take(60),
        "fromPhotoURL" to actor.photoURL,
        "postId" to postId,
        "challengeId" to challengeId,
        "preview" to preview.trim().take(120),
        "createdAt" to FieldValue.serverTimestamp(),
        "read" to false,
    )

    fun map(id: String, data: Map<String, Any?>) = AppNotification(
        id = id,
        type = NotificationType.of(data.str("type")),
        fromUid = data.str("fromUid"),
        fromName = data.str("fromName", "Alguien"),
        fromPhotoURL = data.str("fromPhotoURL"),
        postId = data.str("postId"),
        challengeId = data.str("challengeId"),
        preview = data.str("preview"),
        createdAtMs = data.millis("createdAt") ?: System.currentTimeMillis(),
        read = data.bool("read"),
    )

    suspend fun markRead(uid: String, ids: List<String>) {
        if (ids.isEmpty()) return
        val batch = Db.firestore.batch()
        ids.forEach { batch.update(ref(uid, it), "read", true) }
        batch.commit().await()
    }
}
