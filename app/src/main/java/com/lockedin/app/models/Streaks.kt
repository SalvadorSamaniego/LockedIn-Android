package com.lockedin.app.models

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Fecha local en formato YYYY-MM-DD (la racha se cuenta por día del usuario, no UTC). */
fun dayKey(date: LocalDate = LocalDate.now()): String = date.toString()

fun yesterdayKey(): String = dayKey(LocalDate.now().minusDays(1))

private fun twoDaysAgoKey(): String = dayKey(LocalDate.now().minusDays(2))

/** Semana actual, identificada por la fecha de su lunes. Un comodín de racha por semana. */
fun weekKey(date: LocalDate = LocalDate.now()): String =
    dayKey(date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))

/** Lo mínimo para calcular rachas; lo cumplen el perfil privado y el público. */
interface StreakFields {
    val racha: Int
    val ultimoDiaActivo: String
    val comodinSemana: String
}

/** true si esta semana todavía no se usó el comodín. */
fun comodinDisponible(profile: StreakFields?): Boolean = profile?.comodinSemana != weekKey()

/** La racha se salva con el comodín: faltó exactamente ayer y queda comodín esta semana. */
fun rachaEnRiesgo(profile: StreakFields?): Boolean =
    (profile?.racha ?: 0) > 0 && profile?.ultimoDiaActivo == twoDaysAgoKey() && comodinDisponible(profile)

/** Racha visible: si el último día activo fue antes de ayer, la racha ya se rompió. */
fun effectiveStreak(profile: StreakFields?): Int {
    val last = profile?.ultimoDiaActivo.orEmpty()
    if (last.isEmpty()) return 0
    return if (last == dayKey() || last == yesterdayKey() || rachaEnRiesgo(profile)) profile?.racha ?: 0 else 0
}

/** Valores crudos de `users/{uid}` dentro de una transacción. */
data class StreakData(
    override val racha: Int,
    val rachaMax: Int,
    override val ultimoDiaActivo: String,
    override val comodinSemana: String,
) : StreakFields

/** Calcula la racha después de una actividad hoy. Si faltó solo ayer, gasta el comodín de la semana. */
fun nextStreak(data: StreakData): Map<String, Any> {
    val today = dayKey()
    var comodin: String? = null
    val racha = when {
        data.ultimoDiaActivo == today -> maxOf(data.racha, 1)
        data.ultimoDiaActivo == yesterdayKey() -> data.racha + 1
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
