package com.lockedin.app.models

import com.lockedin.app.db.local.FieldValue
import com.lockedin.app.db.local.SetOptions
import com.lockedin.app.db.Db
import com.lockedin.app.db.int
import com.lockedin.app.db.map
import com.lockedin.app.db.str
import com.lockedin.app.db.strings
import com.lockedin.app.reminders.ReminderSettings
import kotlinx.coroutines.tasks.await

/** `users/{uid}`: perfil privado (solo el dueño lo lee). */
data class UserProfile(
    val nombre: String,
    val email: String,
    override val racha: Int,
    val rachaMax: Int,
    override val ultimoDiaActivo: String,
    val puntos: Int,
    /** Porcentaje por eje, con la llave de [Axis.key]. */
    val ejes: Map<String, Int>,
    val proposito: String,
    val bio: String,
    val photoURL: String,
    val retoDelDia: String,
    /** IDs de [COMMUNITIES] a las que pertenece. */
    val comunidades: List<String>,
    /** Ejes en los que la persona quiere enfocarse (1 a 3), elegidos en la bienvenida. */
    val ejesFoco: List<String>,
    /** false al registrarse; true al terminar u omitir la bienvenida; null en cuentas viejas. */
    val bienvenidaCompletada: Boolean?,
    val recordatorio: ReminderSettings?,
    override val comodinSemana: String,
) : StreakFields {
    fun pct(axis: Axis): Int = ejes[axis.key] ?: 0
}

/** `profiles/{uid}`: copia pública del perfil (nunca el email). */
data class PublicProfile(
    val uid: String,
    val nombre: String,
    override val racha: Int,
    val rachaMax: Int,
    override val ultimoDiaActivo: String,
    val puntos: Int,
    val ejes: Map<String, Int>,
    val bio: String,
    val proposito: String,
    val photoURL: String,
    val comunidades: List<String>,
    override val comodinSemana: String,
) : StreakFields {
    fun pct(axis: Axis): Int = ejes[axis.key] ?: 0
}

private val INITIAL_AXES: Map<String, Map<String, Int>> = Axis.entries.associate { it.key to mapOf("pct" to 0) }

private fun mapAxes(data: Map<String, Any?>): Map<String, Int> {
    val ejes = data.map("ejes")
    return Axis.entries.associate { axis -> axis.key to ejes.map(axis.key).int("pct") }
}

fun mapUserProfile(data: Map<String, Any?>): UserProfile {
    val reminder = data["recordatorio"] as? Map<*, *>
    return UserProfile(
        nombre = data.str("nombre"),
        email = data.str("email"),
        racha = data.int("racha"),
        rachaMax = data.int("rachaMax"),
        ultimoDiaActivo = data.str("ultimoDiaActivo"),
        puntos = data.int("puntos"),
        ejes = mapAxes(data),
        proposito = data.str("proposito"),
        bio = data.str("bio"),
        photoURL = data.str("photoURL"),
        retoDelDia = data.str("retoDelDia"),
        comunidades = data.strings("comunidades"),
        ejesFoco = data.strings("ejesFoco"),
        bienvenidaCompletada = data["bienvenidaCompletada"] as? Boolean,
        recordatorio = reminder?.let {
            ReminderSettings(
                activo = it["activo"] == true,
                hora = (it["hora"] as? Number)?.toInt() ?: 20,
                minuto = (it["minuto"] as? Number)?.toInt() ?: 0,
            )
        },
        comodinSemana = data.str("comodinSemana"),
    )
}

fun mapPublicProfile(uid: String, data: Map<String, Any?>): PublicProfile = PublicProfile(
    uid = uid,
    nombre = data.str("nombre"),
    racha = data.int("racha"),
    rachaMax = data.int("rachaMax"),
    ultimoDiaActivo = data.str("ultimoDiaActivo"),
    puntos = data.int("puntos"),
    ejes = mapAxes(data),
    bio = data.str("bio"),
    proposito = data.str("proposito"),
    photoURL = data.str("photoURL"),
    comunidades = data.strings("comunidades"),
    comodinSemana = data.str("comodinSemana"),
)

/** Campos que se copian a `profiles/{uid}` (deben coincidir con el hasOnly de las reglas). */
fun toPublicProfileData(p: UserProfile): Map<String, Any> = mapOf(
    "nombre" to p.nombre,
    "racha" to p.racha,
    "rachaMax" to p.rachaMax,
    "ultimoDiaActivo" to p.ultimoDiaActivo,
    "puntos" to p.puntos,
    "ejes" to Axis.entries.associate { it.key to mapOf("pct" to p.pct(it)) },
    "bio" to p.bio,
    "proposito" to p.proposito,
    "photoURL" to p.photoURL,
    "comunidades" to p.comunidades,
    "comodinSemana" to p.comodinSemana,
)

/** Usuarios nuevos (false) y cuentas viejas sin propósito ven la bienvenida. */
fun needsOnboarding(profile: UserProfile?): Boolean {
    if (profile == null || profile.bienvenidaCompletada == true) return false
    return profile.bienvenidaCompletada == false || profile.proposito.isBlank()
}

private fun streakData(data: Map<String, Any?>) = StreakData(
    racha = data.int("racha"),
    rachaMax = data.int("rachaMax"),
    ultimoDiaActivo = data.str("ultimoDiaActivo"),
    comodinSemana = data.str("comodinSemana"),
)

data class OnboardingAnswers(val proposito: String, val ejesFoco: List<Axis>, val comunidades: List<String>)

/** Escrituras sobre el perfil propio (antes vivían en AuthContext). */
object Users {

    /** Documento inicial de `users/{uid}` al registrarse. */
    suspend fun createProfile(uid: String, nombre: String, email: String?) {
        Db.user(uid).set(
            mapOf(
                "nombre" to nombre,
                "email" to email,
                "racha" to 0,
                "rachaMax" to 0,
                "puntos" to 0,
                "ejes" to INITIAL_AXES,
                "proposito" to "",
                "bio" to "",
                "bienvenidaCompletada" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    /** Copia pública del perfil; solo se llama cuando algo cambió. */
    suspend fun publishPublicProfile(uid: String, profile: UserProfile) {
        Db.profiles().document(uid).set(toPublicProfileData(profile)).await()
    }

    /** Registra un avance: +5% en el eje (máx. 100), racha del día y +5 puntos si subió. Devuelve el nuevo %. */
    suspend fun recordAxisProgress(uid: String, axis: Axis, description: String, dailyChallenge: Boolean = false): Int {
        val userRef = Db.user(uid)
        val entryRef = Db.userCol(uid, "axisEntries").document()
        val rewardRef = Db.userCol(uid, "pointEvents").document("axis-${entryRef.id}")

        return Db.firestore.runTransaction { tx ->
            val snapshot = tx.get(userRef)
            val rewardSnapshot = tx.get(rewardRef)
            if (!snapshot.exists()) throw IllegalStateException("No encontramos el perfil de usuario.")
            val data = snapshot.data ?: emptyMap()
            val currentPct = data.map("ejes").map(axis.key).int("pct")
            val nextPct = minOf(currentPct + 5, 100)
            val earnsPoints = nextPct > currentPct && !rewardSnapshot.exists()

            val update = mutableMapOf<String, Any>("ejes.${axis.key}.pct" to nextPct)
            update.putAll(nextStreak(streakData(data)))
            if (dailyChallenge) update["retoDelDia"] = dayKey()
            if (earnsPoints) update["puntos"] = data.int("puntos") + 5
            tx.update(userRef, update)
            if (earnsPoints) {
                tx.set(rewardRef, mapOf("puntos" to 5, "motivo" to "registrar-avance", "createdAt" to FieldValue.serverTimestamp()))
            }
            tx.set(
                entryRef,
                mapOf(
                    "eje" to axis.label,
                    "descripcion" to description.trim(),
                    "incremento" to nextPct - currentPct,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            nextPct
        }.await()
    }

    /** Puntos con id fijo: si la recompensa ya existe, no se vuelve a dar. Devuelve el total. */
    suspend fun awardPoints(uid: String, rewardId: String, points: Int, reason: String): Int {
        val userRef = Db.user(uid)
        val rewardRef = Db.userCol(uid, "pointEvents").document(rewardId)
        return Db.firestore.runTransaction { tx ->
            val userSnapshot = tx.get(userRef)
            val rewardSnapshot = tx.get(rewardRef)
            if (!userSnapshot.exists()) throw IllegalStateException("No encontramos el perfil de usuario.")
            val current = (userSnapshot.data ?: emptyMap()).int("puntos")
            if (rewardSnapshot.exists()) return@runTransaction current
            val total = current + points
            tx.update(userRef, "puntos", total)
            tx.set(rewardRef, mapOf("puntos" to points, "motivo" to reason, "createdAt" to FieldValue.serverTimestamp()))
            total
        }.await()
    }

    /** Usado por publishPost: +10 puntos y racha en la misma transacción que crea el post. */
    internal fun postRewardUpdate(data: Map<String, Any?>): Map<String, Any> =
        buildMap {
            put("puntos", data.int("puntos") + 10)
            putAll(nextStreak(streakData(data)))
        }

    suspend fun updateProfileInfo(uid: String, nombre: String? = null, bio: String? = null, proposito: String? = null) {
        val clean = mutableMapOf<String, Any>()
        nombre?.let { clean["nombre"] = it.trim().take(40) }
        bio?.let { clean["bio"] = it.trim().take(160) }
        proposito?.let { clean["proposito"] = it.trim().take(120) }
        if (clean["nombre"] == "") throw IllegalArgumentException("Tu nombre no puede estar vacío.")
        Db.user(uid).update(clean).await()
        (clean["nombre"] as? String)?.let { name ->
            runCatching {
                Db.auth.currentUser?.updateProfile(
                    com.lockedin.app.db.local.UserProfileChangeRequest.Builder().setDisplayName(name).build(),
                )?.await()
            }
        }
    }

    /** Seguir / dejar de seguir. Devuelve true si ahora lo sigo. */
    suspend fun toggleFollow(actor: Actor, targetUid: String, isFollowing: Boolean): Boolean {
        if (targetUid == actor.uid) return false
        val followingRef = Db.userCol(actor.uid, "following").document(targetUid)
        val followerRef = Db.userCol(targetUid, "followers").document(actor.uid)
        val followNotification = Notifications.ref(targetUid, NotificationIds.follow(actor.uid))
        val batch = Db.firestore.batch()
        if (isFollowing) {
            batch.delete(followingRef)
            batch.delete(followerRef)
            batch.delete(followNotification)
        } else {
            batch.set(followingRef, mapOf("uid" to targetUid, "createdAt" to FieldValue.serverTimestamp()))
            batch.set(followerRef, mapOf("uid" to actor.uid, "createdAt" to FieldValue.serverTimestamp()))
            batch.set(followNotification, Notifications.build(NotificationType.FOLLOW, actor))
        }
        batch.commit().await()
        return !isFollowing
    }

    /** Unirse / salir de una comunidad. Devuelve true si ahora es miembro. */
    suspend fun toggleCommunity(uid: String, communityId: String, isMember: Boolean): Boolean {
        Db.user(uid).update(
            "comunidades",
            if (isMember) FieldValue.arrayRemove(communityId) else FieldValue.arrayUnion(communityId),
        ).await()
        return !isMember
    }

    suspend fun completeOnboarding(uid: String, answers: OnboardingAnswers) {
        val fields = mutableMapOf<String, Any>(
            "bienvenidaCompletada" to true,
            "ejesFoco" to answers.ejesFoco.take(3).map { it.label },
        )
        val purpose = answers.proposito.trim().take(120)
        if (purpose.isNotEmpty()) fields["proposito"] = purpose
        if (answers.comunidades.isNotEmpty()) fields["comunidades"] = FieldValue.arrayUnion(*answers.comunidades.toTypedArray())
        Db.user(uid).update(fields).await()
    }

    suspend fun updateReminder(uid: String, settings: ReminderSettings) {
        Db.user(uid).set(
            mapOf(
                "recordatorio" to mapOf(
                    "activo" to settings.activo,
                    "hora" to settings.hora % 24,
                    "minuto" to settings.minuto % 60,
                ),
            ),
            SetOptions.merge(),
        ).await()
    }
}
