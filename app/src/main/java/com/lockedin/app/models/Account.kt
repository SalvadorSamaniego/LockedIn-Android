package com.lockedin.app.models

import com.lockedin.app.db.remote.EmailAuthProvider
import com.lockedin.app.db.remote.DocumentSnapshot
import com.lockedin.app.db.Db
import kotlinx.coroutines.tasks.await

object Account {
    private suspend fun deleteInBatches(docs: List<DocumentSnapshot>) {
        docs.chunked(400).forEach { chunk ->
            val batch = Db.firestore.batch()
            chunk.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    /**
     * Elimina la cuenta y sus datos. Pide la contraseña porque Firebase exige un inicio de sesión reciente.
     * Orden: retos → publicaciones → seguimientos → perfil → subcolecciones → usuario de Auth.
     */
    suspend fun delete(password: String) {
        val current = Db.auth.currentUser ?: throw IllegalStateException("No hay sesión iniciada.")
        val email = current.email ?: throw IllegalStateException("No hay sesión iniciada.")
        current.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        val uid = current.uid

        // 1. Salir de los retos compartidos (baja el contador y quita mi lugar en el ranking).
        Db.userCol(uid, "challenges").get().await().documents.forEach { doc ->
            val mine = mapMyChallenge(doc.id, doc.data ?: emptyMap())
            runCatching { Challenges.leave(uid, mine.id, mine.shared) }
        }

        // 2. Mis publicaciones y sus fotos.
        Db.posts().whereEqualTo("authorUid", uid).get().await().documents.forEach { post ->
            Moderation.deleteMyPost(uid, post.id, !post.getString("imageUrl").isNullOrEmpty())
        }

        // 3. A quién sigo (y mi lugar en sus seguidores) y quién me sigue.
        Db.userCol(uid, "following").get().await().documents.forEach { f ->
            val batch = Db.firestore.batch()
            batch.delete(f.reference)
            batch.delete(Db.userCol(f.id, "followers").document(uid))
            batch.commit().await()
        }
        deleteInBatches(Db.userCol(uid, "followers").get().await().documents)

        // 4. Perfil público y privado. Después se pueden borrar los historiales de puntos.
        Db.profiles().document(uid).delete().await()
        Db.user(uid).delete().await()
        for (name in listOf("goals", "challenges", "notifications", "blocked", "axisEntries", "pointEvents")) {
            deleteInBatches(Db.userCol(uid, name).get().await().documents)
        }

        // 5. Por último, el usuario de Firebase Auth (cierra la sesión).
        current.delete().await()
    }
}
