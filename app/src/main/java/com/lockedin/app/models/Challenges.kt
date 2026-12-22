package com.lockedin.app.models

import com.lockedin.app.db.remote.DocumentReference
import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.remote.Query
import com.lockedin.app.db.Db
import com.lockedin.app.db.int
import com.lockedin.app.db.str
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

/*
 * Retos: hábitos de N días con un check-in diario.
 * - `challenges/{id}`: reto público compartido, con `participantCount`.
 * - `challenges/{id}/participants/{uid}`: avance público de cada persona (ranking).
 * - `users/{uid}/challenges/{id}`: mi copia privada (también la de los retos privados). El perfil la lee.
 */

enum class ChallengeVisibility(val label: String) { PUBLICO("Público"), PRIVADO("Privado") }

data class ChallengeInfo(
    val name: String,
    val hashtag: String,
    val axis: Axis,
    val description: String,
    val durationDays: Int,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name,
        "hashtag" to hashtag,
        "axis" to axis.label,
        "description" to description,
        "durationDays" to durationDays,
    )
}

data class PublicChallenge(
    val id: String,
    val info: ChallengeInfo,
    val participantCount: Int,
    val creatorName: String,
    val template: Boolean = false,
)

data class MyChallenge(
    val id: String,
    val info: ChallengeInfo,
    val checkIns: Int,
    val lastCheckIn: String,
    val racha: Int,
    val progress: Int,
    val visibility: ChallengeVisibility,
    /** true si existe `challenges/{id}` (ranking compartido). */
    val shared: Boolean,
) {
    val name get() = info.name
    val hashtag get() = info.hashtag
    val axis get() = info.axis
    val durationDays get() = info.durationDays
    val finished get() = checkIns >= durationDays
    val doneToday get() = lastCheckIn == dayKey()
}

data class Participant(val uid: String, val nombre: String, val photoURL: String, val checkIns: Int, val lastCheckIn: String, val racha: Int)

data class CheckInResult(val day: Int, val completed: Boolean, val already: Boolean)

/** Retos sugeridos: se crean en Firestore la primera vez que alguien se une. */
val CHALLENGE_TEMPLATES = listOf(
    "popular-1" to ChallengeInfo("Despierta a las 6", "#ModoAM", Axis.FISICO, "Empieza tu mañana con movimiento y energía.", 14),
    "popular-2" to ChallengeInfo("Una hora sin pantalla", "#Enfoque60", Axis.MENTAL, "Reserva 60 minutos al día para concentrarte.", 7),
    "popular-3" to ChallengeInfo("Ahorro constante", "#Ahorro90", Axis.FINANCIERO, "Aparta una cantidad fija cada día, aunque sea poca.", 30),
    "popular-4" to ChallengeInfo("10 páginas al día", "#Lectura30", Axis.MENTAL, "Diez páginas diarias. En un mes, un libro terminado.", 30),
    "popular-5" to ChallengeInfo("Llama a alguien que quieres", "#ConectarMejor", Axis.SOCIAL, "Una llamada o mensaje sincero al día.", 7),
)

fun makeHashtag(name: String): String {
    val compact = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-zA-Z0-9]+"), "")
    return "#${compact.ifEmpty { "Reto" }}"
}

private fun infoFrom(data: Map<String, Any?>, durationDefault: Int = 30) = ChallengeInfo(
    name = data.str("name", "Reto"),
    hashtag = data.str("hashtag"),
    axis = Axis.of(data.str("axis", "Mental")),
    description = data.str("description"),
    durationDays = data.int("durationDays", durationDefault).takeIf { it > 0 } ?: durationDefault,
)

/** Normaliza un doc de `users/{uid}/challenges`, incluidos los retos viejos (progreso en %, sin check-ins). */
fun mapMyChallenge(id: String, data: Map<String, Any?>): MyChallenge {
    val duration = (data.int("durationDays").takeIf { it > 0 } ?: data.int("daysLeft").takeIf { it > 0 } ?: 30)
    val progress = data.int("progress")
    val checkIns = if (data["checkIns"] != null) data.int("checkIns") else (progress / 100.0 * duration).roundToInt()
    return MyChallenge(
        id = id,
        info = infoFrom(data).copy(durationDays = duration),
        checkIns = checkIns,
        lastCheckIn = data.str("lastCheckIn"),
        racha = data.int("racha"),
        progress = minOf(100, (checkIns.toDouble() / duration * 100).roundToInt()),
        visibility = if (data["visibility"] == "Privado") ChallengeVisibility.PRIVADO else ChallengeVisibility.PUBLICO,
        shared = data["shared"] == true,
    )
}

fun mapPublicChallenge(id: String, data: Map<String, Any?>) = PublicChallenge(
    id = id,
    info = infoFrom(data),
    participantCount = data.int("participantCount"),
    creatorName = data.str("creatorName"),
)

fun mapParticipant(id: String, data: Map<String, Any?>) = Participant(
    uid = id,
    nombre = data.str("nombre"),
    photoURL = data.str("photoURL"),
    checkIns = data.int("checkIns"),
    lastCheckIn = data.str("lastCheckIn"),
    racha = data.int("racha"),
)

fun participantsLabel(count: Int): String =
    if (count == 0) "Sé el primero" else "${formatCount(count)} ${if (count == 1) "participante" else "participantes"}"

object Challenges {
    private fun challengeRef(id: String): DocumentReference = Db.challenges().document(id)
    private fun participantRef(id: String, uid: String): DocumentReference = challengeRef(id).collection("participants").document(uid)
    private fun myChallengeRef(uid: String, id: String): DocumentReference = Db.userCol(uid, "challenges").document(id)

    fun mine(uid: String): Query = Db.userCol(uid, "challenges")
    fun myChallenge(uid: String, id: String): DocumentReference = myChallengeRef(uid, id)
    fun popular(): Query = Db.challenges().orderBy("participantCount", Query.Direction.DESCENDING).limit(20)
    fun doc(id: String): DocumentReference = challengeRef(id)
    fun ranking(id: String): Query =
        challengeRef(id).collection("participants").orderBy("checkIns", Query.Direction.DESCENDING).limit(50)

    private fun newParticipant(actor: Actor): Map<String, Any> = mapOf(
        "uid" to actor.uid,
        "nombre" to actor.name.take(60),
        "photoURL" to actor.photoURL,
        "checkIns" to 0,
        "lastCheckIn" to "",
        "racha" to 0,
        "joinedAt" to FieldValue.serverTimestamp(),
    )

    private fun newMyChallenge(info: ChallengeInfo, visibility: ChallengeVisibility): Map<String, Any> =
        info.toMap() + mapOf(
            "checkIns" to 0,
            "lastCheckIn" to "",
            "racha" to 0,
            "progress" to 0,
            "visibility" to visibility.label,
            "shared" to (visibility == ChallengeVisibility.PUBLICO),
            "createdAt" to FieldValue.serverTimestamp(),
        )

    private fun creatorFields(actor: Actor): Map<String, Any> = mapOf(
        "creatorUid" to actor.uid,
        "creatorName" to actor.name.take(60),
        "participantCount" to 1,
        "createdAt" to FieldValue.serverTimestamp(),
    )

    /** Me une a un reto público. Si es una plantilla que nadie ha usado, la crea. */
    suspend fun join(actor: Actor, id: String) {
        val template = CHALLENGE_TEMPLATES.firstOrNull { it.first == id }?.second
        val joined = Db.firestore.runTransaction { tx ->
            val challengeSnapshot = tx.get(challengeRef(id))
            val participantSnapshot = tx.get(participantRef(id, actor.uid))
            if (participantSnapshot.exists()) return@runTransaction null
            val info: ChallengeInfo
            var creatorUid = actor.uid
            if (challengeSnapshot.exists()) {
                val data = challengeSnapshot.data ?: emptyMap()
                info = infoFrom(data)
                creatorUid = data.str("creatorUid")
                tx.update(challengeRef(id), "participantCount", data.int("participantCount") + 1)
            } else if (template != null) {
                info = template
                tx.set(challengeRef(id), info.toMap() + creatorFields(actor))
            } else {
                throw IllegalStateException("Este reto ya no existe.")
            }
            tx.set(participantRef(id, actor.uid), newParticipant(actor))
            tx.set(myChallengeRef(actor.uid, id), newMyChallenge(info, ChallengeVisibility.PUBLICO))
            creatorUid to info
        }.await()

        // Aviso a quien creó el reto (si no soy yo). Si falla, unirse ya funcionó.
        if (joined != null && joined.first.isNotEmpty() && joined.first != actor.uid) {
            runCatching {
                Notifications.ref(joined.first, NotificationIds.challengeJoin(id, actor.uid))
                    .set(
                        Notifications.build(
                            NotificationType.CHALLENGE_JOIN,
                            actor,
                            challengeId = id,
                            preview = "${joined.second.hashtag} · ${joined.second.name}",
                        ),
                    ).await()
            }
        }
    }

    /** Avisa a quienes iban empatados conmigo y ahora quedan un día atrás. */
    suspend fun notifyPassed(actor: Actor, challenge: MyChallenge, day: Int) {
        if (day < 2) return
        val snapshot = challengeRef(challenge.id).collection("participants")
            .whereEqualTo("checkIns", day - 1)
            .limit(6)
            .get()
            .await()
        val batch = Db.firestore.batch()
        var count = 0
        snapshot.documents.forEach { d ->
            if (d.id == actor.uid) return@forEach
            batch.set(
                Notifications.ref(d.id, NotificationIds.challengePass(challenge.id, actor.uid)),
                Notifications.build(
                    NotificationType.CHALLENGE_PASS,
                    actor,
                    challengeId = challenge.id,
                    preview = "${challenge.hashtag.ifEmpty { challenge.name }} · va en el día $day",
                ),
            )
            count += 1
        }
        if (count > 0) batch.commit().await()
    }

    /** Crea un reto. Los públicos se comparten con ranking; los privados solo viven en mi perfil. */
    suspend fun create(actor: Actor, info: ChallengeInfo, visibility: ChallengeVisibility): String {
        if (visibility == ChallengeVisibility.PRIVADO) {
            val ref = Db.userCol(actor.uid, "challenges").document()
            ref.set(newMyChallenge(info, ChallengeVisibility.PRIVADO)).await()
            return ref.id
        }
        val ref = Db.challenges().document()
        val batch = Db.firestore.batch()
        batch.set(ref, info.toMap() + creatorFields(actor))
        batch.set(participantRef(ref.id, actor.uid), newParticipant(actor))
        batch.set(myChallengeRef(actor.uid, ref.id), newMyChallenge(info, ChallengeVisibility.PUBLICO))
        batch.commit().await()
        return ref.id
    }

    /** Check-in de hoy. Devuelve el día alcanzado y si con él se completó el reto. */
    suspend fun checkIn(uid: String, id: String): CheckInResult {
        val today = dayKey()
        return Db.firestore.runTransaction { tx ->
            val mySnapshot = tx.get(myChallengeRef(uid, id))
            if (!mySnapshot.exists()) throw IllegalStateException("No estás en este reto.")
            val mine = mapMyChallenge(id, mySnapshot.data ?: emptyMap())
            val participantSnapshot = if (mine.shared) tx.get(participantRef(id, uid)) else null
            if (mine.lastCheckIn == today || mine.checkIns >= mine.durationDays) {
                return@runTransaction CheckInResult(mine.checkIns, completed = false, already = true)
            }
            val checkIns = mine.checkIns + 1
            val racha = if (mine.lastCheckIn == yesterdayKey()) mine.racha + 1 else 1
            val progress = minOf(100, (checkIns.toDouble() / mine.durationDays * 100).roundToInt())
            tx.update(
                myChallengeRef(uid, id),
                mapOf("checkIns" to checkIns, "lastCheckIn" to today, "racha" to racha, "progress" to progress),
            )
            if (participantSnapshot?.exists() == true) {
                tx.update(participantRef(id, uid), mapOf("checkIns" to checkIns, "lastCheckIn" to today, "racha" to racha))
            }
            CheckInResult(checkIns, completed = checkIns >= mine.durationDays, already = false)
        }.await()
    }

    /** Salir de un reto: borra mi copia y, si es compartido, mi lugar en el ranking. */
    suspend fun leave(uid: String, id: String, shared: Boolean) {
        Db.firestore.runTransaction { tx ->
            if (shared) {
                val challengeSnapshot = tx.get(challengeRef(id))
                val participantSnapshot = tx.get(participantRef(id, uid))
                if (challengeSnapshot.exists() && participantSnapshot.exists()) {
                    val count = (challengeSnapshot.data ?: emptyMap()).int("participantCount", 1)
                    tx.update(challengeRef(id), "participantCount", maxOf(0, count - 1))
                    tx.delete(participantRef(id, uid))
                }
            }
            tx.delete(myChallengeRef(uid, id))
            null
        }.await()
    }
}
