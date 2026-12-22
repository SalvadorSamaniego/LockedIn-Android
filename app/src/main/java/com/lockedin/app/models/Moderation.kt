package com.lockedin.app.models

import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.Db
import com.lockedin.app.storage.Storage
import kotlinx.coroutines.tasks.await

enum class ReportType(val wire: String) { POST("post"), COMMENT("comment"), USER("user") }

val REPORT_REASONS = listOf(
    "Spam o publicidad",
    "Acoso o lenguaje de odio",
    "Contenido sexual o violento",
    "Autolesión o peligro",
    "Información falsa",
    "Suplantación de identidad",
    "Otro",
)

data class Target(val uid: String, val nombre: String)

object Moderation {
    /** Guarda un reporte en `reports/`. Se revisa desde la consola de Firebase. */
    suspend fun report(
        reporterUid: String,
        type: ReportType,
        targetUid: String,
        reason: String,
        preview: String = "",
        postId: String = "",
        commentId: String = "",
    ) {
        Db.reports().add(
            mapOf(
                "type" to type.wire,
                "targetUid" to targetUid,
                "postId" to postId,
                "commentId" to commentId,
                "reason" to reason.take(60),
                "preview" to preview.take(300),
                "reporterUid" to reporterUid,
                "status" to "pendiente",
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Bloquear: corta el seguimiento en ambos sentidos que me corresponden y guarda el bloqueo. */
    suspend fun block(myUid: String, target: Target) {
        val batch = Db.firestore.batch()
        batch.set(
            Db.userCol(myUid, "blocked").document(target.uid),
            mapOf("uid" to target.uid, "nombre" to target.nombre.take(60), "createdAt" to FieldValue.serverTimestamp()),
        )
        batch.delete(Db.userCol(myUid, "following").document(target.uid))
        batch.delete(Db.userCol(target.uid, "followers").document(myUid))
        // Deja de seguirme: así ya no ve mis publicaciones para amigos.
        batch.delete(Db.userCol(myUid, "followers").document(target.uid))
        batch.commit().await()
    }

    suspend fun unblock(myUid: String, targetUid: String) {
        Db.userCol(myUid, "blocked").document(targetUid).delete().await()
    }

    /** Borra una publicación mía y su foto, si tiene. */
    suspend fun deleteMyPost(myUid: String, postId: String, hasImage: Boolean) {
        Db.posts().document(postId).delete().await()
        if (hasImage) Storage.deletePostImage(myUid, postId)
    }
}
