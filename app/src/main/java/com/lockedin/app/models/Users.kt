package com.lockedin.app.models

import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.remote.SetOptions
import com.lockedin.app.db.Db
import com.lockedin.app.db.int
import com.lockedin.app.db.map
import com.lockedin.app.db.millis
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
    /** Racha congelada (viaje, enfermedad). Solo en el perfil privado. */
    override val pausa: StreakPause? = null,
    /** Mes (YYYY-MM) de la última pausa: una por mes. */
    val pausaMes: String = "",
    val autoevaluacion: SelfAssessments? = null,
    val enfoque: FocusStats = FocusStats(0, 0),
    val createdAtMs: Long? = null,
    /** Hábitos diarios que la persona se puso en cada eje (llave [Axis.key]). */
    val habitos: Map<String, List<Habit>> = emptyMap(),
    /** Qué hábitos palomeó y en qué día; si no es hoy, todo cuenta como pendiente. */
    val habitosHoy: HabitDay = HabitDay("", emptyMap()),
    /** Color del avatar elegido en Editar perfil: 1 a 5, o 0 = automático. */
    val avatarColor: Int = 0,
) : StreakFields {
    fun habits(axis: Axis): List<Habit> = habitos[axis.key].orEmpty()

    /** IDs palomeados hoy en el eje (solo de hábitos que siguen existiendo). */
    fun doneToday(axis: Axis): Set<String> {
        if (habitosHoy.fecha != dayKey()) return emptySet()
        val ids = habits(axis).map { it.id }.toSet()
        return habitosHoy.hechos[axis.key].orEmpty().filter { it in ids }.toSet()
    }

    /** % del eje hoy: hábitos cumplidos / hábitos del eje. */
    fun pct(axis: Axis): Int {
        val total = habits(axis).size
        return if (total == 0) 0 else doneToday(axis).size * 100 / total
    }

    /** Puede pausar si no hay una pausa en curso o por venir y no la usó este mes. */
    val puedePausar: Boolean
        get() = pausaMes != monthKey() && (pausa == null || pausa.hasta < dayKey())
}

/** Hábito diario de un eje (lo escribe la persona). */
data class Habit(val id: String, val texto: String)

/** Hábitos palomeados en [fecha] por eje. */
data class HabitDay(val fecha: String, val hechos: Map<String, List<String>>)

/** Máximo de hábitos por eje. */
const val MAX_HABITS = 8

private fun mapHabits(data: Map<String, Any?>): Map<String, List<Habit>> =
    Axis.entries.associate { axis ->
        axis.key to ((data.map("habitos")[axis.key] as? List<*>).orEmpty().mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"] as? String ?: return@mapNotNull null
            Habit(id, m["texto"] as? String ?: "")
        })
    }

private fun mapHabitDay(data: Map<String, Any?>): HabitDay {
    val raw = data.map("habitosHoy")
    val hechos = raw.map("hechos")
    return HabitDay(raw.str("fecha"), Axis.entries.associate { it.key to hechos.strings(it.key) })
}

/** "Del 1 al 10, ¿cómo estás en cada área?" — valores por [Axis.key]. */
data class SelfAssessment(val fecha: String, val valores: Map<String, Int>) {
    fun value(axis: Axis): Int = valores[axis.key] ?: 0
}

/** La primera evaluación (al registrarse) y la más reciente, para ver cuánto cambiaste. */
data class SelfAssessments(val inicial: SelfAssessment, val actual: SelfAssessment)

/** Totales de las sesiones de enfoque terminadas. */
data class FocusStats(val sesiones: Int, val minutos: Int)

private fun mapAssessment(value: Any?): SelfAssessment? {
    val map = value as? Map<*, *> ?: return null
    val values = (map["valores"] as? Map<*, *>)?.entries
        ?.mapNotNull { (k, v) -> (k as? String)?.let { key -> (v as? Number)?.toInt()?.let { key to it } } }
        ?.toMap() ?: return null
    return SelfAssessment(map["fecha"] as? String ?: "", values)
}

private fun mapAssessments(data: Map<String, Any?>): SelfAssessments? {
    val raw = data.map("autoevaluacion")
    val inicial = mapAssessment(raw["inicial"]) ?: return null
    return SelfAssessments(inicial, mapAssessment(raw["actual"]) ?: inicial)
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
    val avatarColor: Int = 0,
) : StreakFields {
    fun pct(axis: Axis): Int = ejes[axis.key] ?: 0
}

private val INITIAL_AXES: Map<String, Map<String, Int>> = Axis.entries.associate { it.key to mapOf("pct" to 0) }

/** % por eje del perfil público: solo cuenta si es de hoy (los hábitos se reinician cada día). */
private fun mapAxes(data: Map<String, Any?>): Map<String, Int> {
    val ejes = data.map("ejes")
    val today = dayKey()
    return Axis.entries.associate { axis ->
        val entry = ejes.map(axis.key)
        axis.key to if (entry.str("fecha") == today) entry.int("pct") else 0
    }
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
        pausa = mapStreakPause(data["pausa"]),
        pausaMes = data.str("pausaMes"),
        autoevaluacion = mapAssessments(data),
        enfoque = data.map("enfoque").let { FocusStats(it.int("sesiones"), it.int("minutos")) },
        createdAtMs = data.millis("createdAt"),
        habitos = mapHabits(data),
        habitosHoy = mapHabitDay(data),
        avatarColor = data.int("avatarColor"),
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
    avatarColor = data.int("avatarColor"),
)

/** Campos que se copian a `profiles/{uid}` (deben coincidir con el hasOnly de las reglas). */
fun toPublicProfileData(p: UserProfile): Map<String, Any> = mapOf(
    "nombre" to p.nombre,
    "racha" to p.racha,
    "rachaMax" to p.rachaMax,
    "ultimoDiaActivo" to p.ultimoDiaActivo,
    "puntos" to p.puntos,
    "ejes" to Axis.entries.associate { it.key to mapOf("pct" to p.pct(it), "fecha" to dayKey()) },
    "bio" to p.bio,
    "proposito" to p.proposito,
    "photoURL" to p.photoURL,
    "comunidades" to p.comunidades,
    "comodinSemana" to p.comodinSemana,
    "avatarColor" to p.avatarColor,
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
    pausa = mapStreakPause(data["pausa"]),
)

data class OnboardingAnswers(
    val proposito: String,
    val ejesFoco: List<Axis>,
    val comunidades: List<String>,
    /** Autoevaluación del 1 al 10; vacía si la omitió. */
    val evaluacion: Map<Axis, Int> = emptyMap(),
)

private fun assessmentData(values: Map<Axis, Int>): Map<String, Any> = mapOf(
    "fecha" to dayKey(),
    "valores" to Axis.entries.associate { it.key to (values[it] ?: 5).coerceIn(1, 10) },
)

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

    /**
     * Registra actividad en un eje (reto del día, check-in de reto, sesión de enfoque): racha del día,
     * +5 puntos y una entrada en el historial. El % del eje ya no cambia: sale de los hábitos de hoy.
     */
    suspend fun recordAxisProgress(uid: String, axis: Axis, description: String, dailyChallenge: Boolean = false) {
        val userRef = Db.user(uid)
        val entryRef = Db.userCol(uid, "axisEntries").document()
        val rewardRef = Db.userCol(uid, "pointEvents").document("axis-${entryRef.id}")

        Db.firestore.runTransaction { tx ->
            val snapshot = tx.get(userRef)
            if (!snapshot.exists()) throw IllegalStateException("No encontramos el perfil de usuario.")
            val data = snapshot.data ?: emptyMap()
            val update = mutableMapOf<String, Any>()
            update.putAll(nextStreak(streakData(data)))
            if (dailyChallenge) update["retoDelDia"] = dayKey()
            update["puntos"] = data.int("puntos") + 5
            tx.update(userRef, update)
            tx.set(rewardRef, mapOf("puntos" to 5, "motivo" to "registrar-avance", "createdAt" to FieldValue.serverTimestamp()))
            tx.set(
                entryRef,
                mapOf(
                    "eje" to axis.label,
                    "descripcion" to description.trim(),
                    "incremento" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            )
            Unit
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

    suspend fun updateProfileInfo(uid: String, nombre: String? = null, bio: String? = null, proposito: String? = null, avatarColor: Int? = null) {
        val clean = mutableMapOf<String, Any>()
        avatarColor?.let { clean["avatarColor"] = it.coerceIn(0, 5) }
        nombre?.let { clean["nombre"] = it.trim().take(40) }
        bio?.let { clean["bio"] = it.trim().take(160) }
        proposito?.let { clean["proposito"] = it.trim().take(120) }
        if (clean["nombre"] == "") throw IllegalArgumentException("Tu nombre no puede estar vacío.")
        Db.user(uid).update(clean).await()
        (clean["nombre"] as? String)?.let { name ->
            runCatching {
                Db.auth.currentUser?.updateProfile(
                    com.lockedin.app.db.remote.UserProfileChangeRequest.Builder().setDisplayName(name).build(),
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
        if (answers.evaluacion.isNotEmpty()) {
            val assessment = assessmentData(answers.evaluacion)
            fields["autoevaluacion"] = mapOf("inicial" to assessment, "actual" to assessment)
        }
        Db.user(uid).update(fields).await()
    }

    /** Guarda una autoevaluación. La primera también es la inicial; las siguientes solo cambian la "actual". */
    suspend fun saveSelfAssessment(uid: String, values: Map<Axis, Int>, profile: UserProfile?) {
        val assessment = assessmentData(values)
        val fields = mutableMapOf<String, Any>("autoevaluacion.actual" to assessment)
        if (profile?.autoevaluacion == null) fields["autoevaluacion.inicial"] = assessment
        Db.user(uid).update(fields).await()
    }

    // MARK: Hábitos diarios

    suspend fun addHabit(uid: String, axis: Axis, text: String, current: List<Habit>) {
        val clean = text.trim().take(60)
        if (clean.isEmpty()) throw IllegalArgumentException("Escribe el hábito.")
        if (current.size >= MAX_HABITS) throw IllegalArgumentException("Puedes tener hasta $MAX_HABITS hábitos por eje.")
        val next = current + Habit(java.util.UUID.randomUUID().toString().take(8), clean)
        Db.user(uid).update("habitos.${axis.key}", next.map { mapOf("id" to it.id, "texto" to it.texto) }).await()
    }

    suspend fun removeHabit(uid: String, axis: Axis, id: String, current: List<Habit>) {
        Db.user(uid).update("habitos.${axis.key}", current.filter { it.id != id }.map { mapOf("id" to it.id, "texto" to it.texto) }).await()
    }

    /**
     * Palomea (o despalomea) un hábito de hoy y guarda el % del eje. Palomear cuenta como actividad:
     * suma a la racha, queda en el historial del eje y da +5 puntos una sola vez por hábito y día.
     */
    suspend fun toggleHabit(uid: String, axis: Axis, habit: Habit, done: Boolean) {
        val userRef = Db.user(uid)
        val today = dayKey()
        val entryRef = Db.userCol(uid, "axisEntries").document()
        val rewardRef = Db.userCol(uid, "pointEvents").document("habit-$today-${habit.id}")
        Db.firestore.runTransaction { tx ->
            val snapshot = tx.get(userRef)
            val rewardSnapshot = tx.get(rewardRef)
            if (!snapshot.exists()) throw IllegalStateException("No encontramos el perfil de usuario.")
            val data = snapshot.data ?: emptyMap()
            val profile = mapUserProfile(data)
            val day = profile.habitosHoy.takeIf { it.fecha == today } ?: HabitDay(today, emptyMap())
            val ids = profile.habits(axis).map { it.id }.toSet()
            val before = day.hechos[axis.key].orEmpty().filter { it in ids }.toSet()
            val after = if (done) before + habit.id else before - habit.id
            val hechos = Axis.entries.associate { a -> a.key to (if (a == axis) after.toList() else day.hechos[a.key].orEmpty()) }
            val pct = if (ids.isEmpty()) 0 else after.size * 100 / ids.size
            val update = mutableMapOf<String, Any>(
                "habitosHoy" to mapOf("fecha" to today, "hechos" to hechos),
                "ejes.${axis.key}" to mapOf("pct" to pct, "fecha" to today),
            )
            val firstTime = done && habit.id !in before && !rewardSnapshot.exists()
            if (done && habit.id !in before) update.putAll(nextStreak(streakData(data)))
            if (firstTime) update["puntos"] = data.int("puntos") + 5
            tx.update(userRef, update)
            if (firstTime) {
                tx.set(rewardRef, mapOf("puntos" to 5, "motivo" to "habito", "createdAt" to FieldValue.serverTimestamp()))
                tx.set(entryRef, mapOf("eje" to axis.label, "descripcion" to "Hábito: ${habit.texto}", "incremento" to 0, "createdAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
    }

    /** Congela la racha [days] días. Empieza hoy, o mañana si hoy ya registró algo. */
    suspend fun pauseStreak(uid: String, profile: UserProfile, days: Int) {
        val today = java.time.LocalDate.now()
        val start = if (profile.ultimoDiaActivo == dayKey()) today.plusDays(1) else today
        val end = start.plusDays((days.coerceIn(1, MAX_PAUSE_DAYS) - 1).toLong())
        Db.user(uid).update(
            mapOf(
                "pausa" to mapOf("desde" to dayKey(start), "hasta" to dayKey(end)),
                "pausaMes" to monthKey(),
            ),
        ).await()
    }

    /** Termina la pausa hoy: si aún no empezaba, se borra (la del mes ya cuenta como usada). */
    suspend fun resumeStreak(uid: String, pausa: StreakPause) {
        val update: Any = if (pausa.desde >= dayKey()) FieldValue.delete()
        else mapOf("desde" to pausa.desde, "hasta" to yesterdayKey())
        Db.user(uid).update(mapOf("pausa" to update)).await()
    }

    /** Sesión de enfoque terminada: racha, +10 puntos en total (5 del registro + 5 de la sesión) y totales. */
    suspend fun completeFocusSession(uid: String, axis: Axis, minutes: Int, sessionId: String) {
        recordAxisProgress(uid, axis, "Sesión de enfoque · $minutes min")
        awardPoints(uid, "focus-$sessionId", 5, "sesion-enfoque")
        Db.user(uid).update(
            mapOf(
                "enfoque.sesiones" to FieldValue.increment(1L),
                "enfoque.minutos" to FieldValue.increment(minutes.toLong()),
            ),
        ).await()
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
