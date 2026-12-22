package com.lockedin.app.models

import com.lockedin.app.db.remote.FirebaseUser
import com.lockedin.app.db.remote.DocumentSnapshot
import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.remote.Query
import com.lockedin.app.db.Db
import com.lockedin.app.db.fields
import com.lockedin.app.db.int
import com.lockedin.app.db.millis
import com.lockedin.app.db.str
import com.lockedin.app.storage.Storage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

enum class Visibility(val label: String, val ico: String, val sub: String) {
    PUBLICO("Público", "🌍", "Toda la comunidad"),
    AMIGOS("Amigos", "👥", "Solo quienes me siguen"),
    SOLO_YO("Solo yo", "🔒", "Privado"),
}

data class FeedPost(
    val id: String,
    val user: String,
    val photoURL: String,
    val eje: String,
    val authorUid: String,
    val createdAtMs: Long,
    val stat: String,
    val text: String,
    val imageUrl: String,
    val likes: Int,
    val comments: Int,
    /** ID de comunidad, o '' si no se publicó en una. */
    val comunidad: String,
)

fun mapPost(id: String, data: Map<String, Any?>) = FeedPost(
    id = id,
    user = data.str("authorName", "Usuario"),
    photoURL = data.str("authorPhotoURL"),
    eje = data.str("eje", "Mental"),
    authorUid = data.str("authorUid"),
    createdAtMs = data.millis("createdAt") ?: System.currentTimeMillis(),
    stat = if (data["stat"] == "Con imagen") "" else data.str("stat"),
    text = data.str("text"),
    imageUrl = data.str("imageUrl"),
    likes = data.int("likes"),
    comments = data.int("comments"),
    comunidad = data.str("comunidad"),
)

fun postFrom(doc: DocumentSnapshot): FeedPost = mapPost(doc.id, doc.fields())

data class Comment(
    val id: String,
    val text: String,
    val authorUid: String,
    val authorName: String,
    val authorPhotoURL: String,
    val createdAtMs: Long,
)

fun mapComment(doc: DocumentSnapshot): Comment {
    val data = doc.fields()
    return Comment(
        id = doc.id,
        text = data.str("text"),
        authorUid = data.str("authorUid"),
        authorName = data.str("authorName", "Usuario"),
        authorPhotoURL = data.str("authorPhotoURL"),
        createdAtMs = data.millis("createdAt") ?: System.currentTimeMillis(),
    )
}

data class NewPost(
    val text: String,
    val eje: Axis,
    val visibility: Visibility,
    val stat: String = "",
    val retoIncluido: Boolean = false,
    /** JPEG ya comprimido, listo para Storage. */
    val image: ByteArray? = null,
    /** ID de comunidad; solo se guarda en publicaciones públicas. */
    val comunidad: String = "",
)

class UploadFailedException : Exception("No se pudo subir la foto. Revisa que Firebase Storage esté activado.")

object Posts {
    // Cada consulta debe coincidir con firestore.rules: las reglas no filtran, rechazan la consulta completa.
    fun publicQuery(): Query = Db.posts().whereEqualTo("visibility", Visibility.PUBLICO.label)
    fun byAuthor(uid: String): Query = Db.posts().whereEqualTo("authorUid", uid)
    fun byAuthor(uid: String, visibility: Visibility): Query =
        Db.posts().whereEqualTo("authorUid", uid).whereEqualTo("visibility", visibility.label)
    fun byCommunity(communityId: String): Query =
        Db.posts().whereEqualTo("comunidad", communityId).whereEqualTo("visibility", Visibility.PUBLICO.label)
    fun comments(postId: String): Query =
        Db.posts().document(postId).collection("comments").orderBy("createdAt", Query.Direction.ASCENDING)

    suspend fun publish(user: FirebaseUser, post: NewPost): String {
        val postRef = Db.posts().document()
        val userRef = Db.user(user.uid)
        val rewardRef = Db.userCol(user.uid, "pointEvents").document("post-${postRef.id}")

        var imageUrl = ""
        if (post.image != null) {
            imageUrl = try {
                Storage.uploadPostImage(user.uid, postRef.id, post.image)
            } catch (e: Exception) {
                throw UploadFailedException()
            }
        }

        Db.firestore.runTransaction { tx ->
            val userSnapshot = tx.get(userRef)
            if (!userSnapshot.exists()) throw IllegalStateException("No encontramos el perfil de usuario.")
            val data = userSnapshot.data ?: emptyMap()
            val authorName = data.str("nombre").ifBlank { user.displayName.orEmpty() }
                .ifBlank { user.email?.substringBefore('@').orEmpty() }
                .ifBlank { "Usuario" }
            tx.set(
                postRef,
                mapOf(
                    "text" to post.text.trim(),
                    "eje" to post.eje.label,
                    "authorUid" to user.uid,
                    "authorName" to authorName,
                    "authorEmail" to user.email,
                    "authorPhotoURL" to data.str("photoURL"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "likes" to 0,
                    "comments" to 0,
                    "visibility" to post.visibility.label,
                    "stat" to post.stat,
                    "imageUrl" to imageUrl,
                    "retoIncluido" to post.retoIncluido,
                    "comunidad" to if (post.visibility == Visibility.PUBLICO) post.comunidad else "",
                ),
            )
            tx.update(userRef, Users.postRewardUpdate(data))
            tx.set(
                rewardRef,
                mapOf("puntos" to 10, "motivo" to "publicar-logro", "postId" to postRef.id, "createdAt" to FieldValue.serverTimestamp()),
            )
            null
        }.await()

        return postRef.id
    }

    /** Like / quitar like con su notificación. Devuelve true si quedó con like. */
    suspend fun toggleLike(postId: String, actor: Actor): Boolean {
        val postRef = Db.posts().document(postId)
        val likeRef = postRef.collection("likes").document(actor.uid)
        return Db.firestore.runTransaction { tx ->
            val postSnapshot = tx.get(postRef)
            val likeSnapshot = tx.get(likeRef)
            if (!postSnapshot.exists()) throw IllegalStateException("La publicación ya no existe.")
            val postData = postSnapshot.data ?: emptyMap()
            val count = postData.int("likes")
            val authorUid = postData.str("authorUid")
            val notifyAuthor = authorUid.isNotEmpty() && authorUid != actor.uid
            if (likeSnapshot.exists()) {
                tx.delete(likeRef)
                tx.update(postRef, "likes", maxOf(0, count - 1))
                if (notifyAuthor) tx.delete(Notifications.ref(authorUid, NotificationIds.like(postId, actor.uid)))
                false
            } else {
                tx.set(likeRef, mapOf("uid" to actor.uid, "createdAt" to FieldValue.serverTimestamp()))
                tx.update(postRef, "likes", count + 1)
                if (notifyAuthor) {
                    tx.set(
                        Notifications.ref(authorUid, NotificationIds.like(postId, actor.uid)),
                        Notifications.build(NotificationType.LIKE, actor, postId = postId, preview = postData.str("text")),
                    )
                }
                true
            }
        }.await()
    }

    /** Qué posts de la lista tienen mi like. */
    suspend fun likedIds(uid: String, postIds: List<String>): Set<String> = coroutineScope {
        postIds.map { id ->
            async { if (Db.posts().document(id).collection("likes").document(uid).get().await().exists()) id else null }
        }.awaitAll().filterNotNull().toSet()
    }

    suspend fun isLiked(uid: String, postId: String): Boolean =
        Db.posts().document(postId).collection("likes").document(uid).get().await().exists()

    suspend fun addComment(postId: String, actor: Actor, text: String) {
        val body = text.trim()
        if (body.isEmpty()) throw IllegalArgumentException("Escribe un comentario.")
        val postRef = Db.posts().document(postId)
        val commentRef = postRef.collection("comments").document()
        val postSnapshot = postRef.get().await()
        if (!postSnapshot.exists()) throw IllegalStateException("La publicación ya no existe.")
        val postAuthorUid = postSnapshot.getString("authorUid").orEmpty()
        val batch = Db.firestore.batch()
        batch.set(
            commentRef,
            mapOf(
                "text" to body.take(500),
                "authorUid" to actor.uid,
                "authorName" to actor.name,
                "authorPhotoURL" to actor.photoURL,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.update(postRef, "comments", FieldValue.increment(1))
        if (postAuthorUid.isNotEmpty() && postAuthorUid != actor.uid) {
            batch.set(
                Notifications.ref(postAuthorUid, NotificationIds.comment(commentRef.id)),
                Notifications.build(NotificationType.COMMENT, actor, postId = postId, preview = body),
            )
        }
        batch.commit().await()
    }

    suspend fun deleteComment(postId: String, commentId: String, myUid: String) {
        val postRef = Db.posts().document(postId)
        val postAuthorUid = postRef.get().await().getString("authorUid").orEmpty()
        val batch = Db.firestore.batch()
        batch.delete(postRef.collection("comments").document(commentId))
        batch.update(postRef, "comments", FieldValue.increment(-1))
        if (postAuthorUid.isNotEmpty() && postAuthorUid != myUid) {
            batch.delete(Notifications.ref(postAuthorUid, NotificationIds.comment(commentId)))
        }
        batch.commit().await()
    }
}
