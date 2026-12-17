package com.lockedin.app.models

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Fecha local en formato YYYY-MM-DD (la racha se cuenta por día del usuario, no UTC). */
fun dayKey(date: LocalDate = LocalDate.now()): String = date.toString()

fun yesterdayKey(): String = dayKey(LocalDate.now().minusDays(1))

/** Mes actual como YYYY-MM (una pausa de racha por mes). */
fun monthKey(date: LocalDate = LocalDate.now()): String = date.toString().take(7)

/** Semana actual, identificada por la fecha de su lunes. Un comodín de racha por semana. */
fun weekKey(date: LocalDate = LocalDate.now()): String =
    dayKey(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))

/** Racha congelada del día [desde] al día [hasta] (ambos incluidos). */
data class StreakPause(val desde: String, val hasta: String) {
    fun covers(date: LocalDate): Boolean {
        val key = dayKey(date)
        return key >= desde && key <= hasta
    }
}

/** Máximo de días por pausa; una pausa por mes. */
const val MAX_PAUSE_DAYS = 7

/** Lo mínimo para calcular rachas; lo cumplen el perfil privado y el público. */
interface StreakFields {
    val racha: Int
    val ultimoDiaActivo: String
    val comodinSemana: String
    /** Solo el perfil privado la conoce; el público siempre es null. */
    val pausa: StreakPause? get() = null
}

/** true si esta semana todavía no se usó el comodín. */
fun comodinDisponible(profile: StreakFields?): Boolean = profile?.comodinSemana != weekKey()

/** true si hoy cae dentro de la pausa. */
fun rachaEnPausa(profile: StreakFields?): Boolean = profile?.pausa?.covers(LocalDate.now()) == true

/**
 * Días sin actividad entre el último día activo y hoy (sin contar ninguno de los dos),
 * descontando los días en pausa. Se detiene en 2: más de un día perdido ya rompe la racha.
 */
private fun missedDays(profile: StreakFields?): Int {
    val last = runCatching { LocalDate.parse(profile?.ultimoDiaActivo.orEmpty()) }.getOrNull() ?: return Int.MAX_VALUE
    val today = LocalDate.now()
    var day = last.plusDays(1)
    var missed = 0
    while (day.isBefore(today) && missed < 2) {
        if (profile?.pausa?.covers(day) != true) missed += 1
        day = day.plusDays(1)
    }
    return missed
}

/** La racha se salva con el comodín: faltó exactamente un día y queda comodín esta semana. */
fun rachaEnRiesgo(profile: StreakFields?): Boolean =
    (profile?.racha ?: 0) > 0 && profile?.ultimoDiaActivo != dayKey() && missedDays(profile) == 1 && comodinDisponible(profile)

/** Racha visible: se rompe si faltó más de un día (o uno sin comodín), sin contar los días en pausa. */
fun effectiveStreak(profile: StreakFields?): Int {
    val last = profile?.ultimoDiaActivo.orEmpty()
    if (last.isEmpty()) return 0
    if (last == dayKey()) return profile?.racha ?: 0
    return if (missedDays(profile) == 0 || rachaEnRiesgo(profile)) profile?.racha ?: 0 else 0
}

/** Valores crudos de `users/{uid}` dentro de una transacción. */
data class StreakData(
    override val racha: Int,
    val rachaMax: Int,
    override val ultimoDiaActivo: String,
    override val comodinSemana: String,
    override val pausa: StreakPause? = null,
) : StreakFields

/** Calcula la racha después de una actividad hoy. Si faltó un día, gasta el comodín de la semana. */
fun nextStreak(data: StreakData): Map<String, Any> {
    val today = dayKey()
    var comodin: String? = null
    val racha = when {
        data.ultimoDiaActivo == today -> maxOf(data.racha, 1)
        data.ultimoDiaActivo.isEmpty() -> 1
        missedDays(data) == 0 -> data.racha + 1
        rachaEnRiesgo(data) -> {
            comodin = weekKey()
            data.racha + 1
        }
        else -> 1
    }
    return buildMap {
        put("racha", racha)
        put("rachaMax", maxOf(data.rachaMax, racha))
        put("ultimoDiaActivo", today)
        comodin?.let { put("comodinSemana", it) }
    }
}

/** Lee `pausa` de un documento de usuario. */
fun mapStreakPause(value: Any?): StreakPause? {
    val map = value as? Map<*, *> ?: return null
    val desde = map["desde"] as? String ?: return null
    val hasta = map["hasta"] as? String ?: return null
    return StreakPause(desde, hasta)
}
