package com.lockedin.app.models

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Una actividad en un eje: avance registrado, check-in de reto, sesión de enfoque o logro publicado. */
data class AxisActivity(val axis: Axis, val date: LocalDate)

/** Puntos ganados en una fecha (de `pointEvents`). */
data class PointsEvent(val points: Int, val date: LocalDate)

fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

/** Área olvidada: un eje sin nada en 3 semanas o más. */
data class ForgottenAxis(val axis: Axis, val weeks: Int, val never: Boolean) {
    val message: String
        get() = if (never) "Aún no registras nada de ${axis.label}. ¿Probamos un reto de 7 días?"
        else "Llevas $weeks semanas sin nada de ${axis.label}. ¿Probamos un reto de 7 días?"
}

/** Resumen de una semana (lunes a domingo) comparado con la anterior. */
data class WeeklySummary(
    val start: LocalDate,
    val perAxis: Map<Axis, Int>,
    val previousPerAxis: Map<Axis, Int>,
    val activeDays: Int,
    val points: Int,
) {
    val total: Int get() = perAxis.values.sum()
    val previousTotal: Int get() = previousPerAxis.values.sum()

    /** Eje con más actividad; en empate, el que más creció contra la semana pasada. */
    val star: Axis?
        get() = perAxis.filterValues { it > 0 }.keys
            .maxWithOrNull(compareBy<Axis> { perAxis[it] ?: 0 }.thenBy { (perAxis[it] ?: 0) - (previousPerAxis[it] ?: 0) })

    /** Cambio contra la semana anterior en %, o null si la anterior estuvo vacía. */
    val change: Int?
        get() = if (previousTotal == 0) null else ((total - previousTotal) * 100.0 / previousTotal).toInt()

    val range: String
        get() {
            val f = DateTimeFormatter.ofPattern("d MMM", ES_MX)
            return "${start.format(f)} – ${start.plusDays(6).format(f)}"
        }

    val comparison: String
        get() = when {
            total == 0 -> "Semana en blanco. Esta semana es otra oportunidad."
            previousTotal == 0 -> "Tu primera semana con actividad. Buen arranque."
            total > previousTotal -> "+${change}% contra la semana pasada ($previousTotal → $total)."
            total < previousTotal -> "${change}% contra la semana pasada ($previousTotal → $total)."
            else -> "Igual que la semana pasada: $total actividades."
        }
}

object Insights {
    const val FORGOTTEN_DAYS = 21

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * El eje con más tiempo sin actividad, si pasa de 3 semanas. Solo cuenta si la cuenta
     * (o su primera actividad) tiene al menos 3 semanas, para no regañar a quien acaba de llegar.
     */
    fun forgottenAxis(activity: List<AxisActivity>, createdAtMs: Long?, today: LocalDate = LocalDate.now()): ForgottenAxis? {
        val since = createdAtMs?.let(::localDate) ?: activity.minOfOrNull { it.date } ?: return null
        if (ChronoUnit.DAYS.between(since, today) < FORGOTTEN_DAYS) return null
        val last = activity.groupBy { it.axis }.mapValues { (_, list) -> list.maxOf { it.date } }
        val candidates = Axis.entries.map { axis ->
            val lastDate = last[axis]
            val days = ChronoUnit.DAYS.between(lastDate ?: since, today)
            Triple(axis, days, lastDate == null)
        }.filter { it.second >= FORGOTTEN_DAYS }
        val worst = candidates.maxByOrNull { it.second } ?: return null
        return ForgottenAxis(worst.first, (worst.second / 7).toInt(), worst.third)
    }

    /** Resumen de la semana que empieza en [start] (por defecto, la semana pasada). */
    fun weekly(activity: List<AxisActivity>, points: List<PointsEvent>, start: LocalDate = mondayOf(LocalDate.now()).minusWeeks(1)): WeeklySummary {
        val end = start.plusDays(7)
        val prevStart = start.minusWeeks(1)
        fun inRange(d: LocalDate, a: LocalDate, b: LocalDate) = !d.isBefore(a) && d.isBefore(b)
        val week = activity.filter { inRange(it.date, start, end) }
        val prev = activity.filter { inRange(it.date, prevStart, start) }
        return WeeklySummary(
            start = start,
            perAxis = Axis.entries.associateWith { axis -> week.count { it.axis == axis } },
            previousPerAxis = Axis.entries.associateWith { axis -> prev.count { it.axis == axis } },
            activeDays = week.map { it.date }.distinct().size,
            points = points.filter { inRange(it.date, start, end) }.sumOf { it.points },
        )
    }
}

// MARK: - Insignias

/** Datos con los que se calculan las insignias. */
data class BadgeStats(
    val rachaMax: Int,
    val posts: Int,
    val goalsDone: Int,
    val challengesDone: Int,
    val focusSessions: Int,
    val assessed: Boolean,
)

enum class Badge(val title: String, val detail: String) {
    PRIMER_LOGRO("Primer logro", "Publica tu primer logro."),
    PRIMER_RETO("Primer reto", "Termina tu primer reto."),
    RACHA_7("7 días", "Llega a 7 días de racha."),
    RACHA_21("21 días", "Llega a 21 días de racha: ya es hábito."),
    RACHA_30("30 días", "Llega a 30 días de racha."),
    RACHA_100("100 días", "Llega a 100 días de racha."),
    PRIMERA_META("Primera meta", "Cumple todos los pasos de una meta."),
    RETOS_10("10 retos", "Termina 10 retos."),
    ENFOQUE("Enfocado", "Termina tu primera sesión de enfoque."),
    ENFOQUE_10("10 sesiones", "Termina 10 sesiones de enfoque."),
    AUTOCONOCIMIENTO("Me conozco", "Haz tu autoevaluación de los 6 ejes."),
    ;

    fun earned(s: BadgeStats): Boolean = when (this) {
        PRIMER_LOGRO -> s.posts >= 1
        PRIMER_RETO -> s.challengesDone >= 1
        RACHA_7 -> s.rachaMax >= 7
        RACHA_21 -> s.rachaMax >= 21
        RACHA_30 -> s.rachaMax >= 30
        RACHA_100 -> s.rachaMax >= 100
        PRIMERA_META -> s.goalsDone >= 1
        RETOS_10 -> s.challengesDone >= 10
        ENFOQUE -> s.focusSessions >= 1
        ENFOQUE_10 -> s.focusSessions >= 10
        AUTOCONOCIMIENTO -> s.assessed
    }

    /** Avance hacia la insignia (0 a 1) para mostrar cuánto falta. */
    fun progress(s: BadgeStats): Float = when (this) {
        PRIMER_LOGRO -> minOf(s.posts, 1).toFloat()
        PRIMER_RETO -> minOf(s.challengesDone, 1).toFloat()
        RACHA_7 -> minOf(s.rachaMax / 7f, 1f)
        RACHA_21 -> minOf(s.rachaMax / 21f, 1f)
        RACHA_30 -> minOf(s.rachaMax / 30f, 1f)
        RACHA_100 -> minOf(s.rachaMax / 100f, 1f)
        PRIMERA_META -> minOf(s.goalsDone, 1).toFloat()
        RETOS_10 -> minOf(s.challengesDone / 10f, 1f)
        ENFOQUE -> minOf(s.focusSessions, 1).toFloat()
        ENFOQUE_10 -> minOf(s.focusSessions / 10f, 1f)
        AUTOCONOCIMIENTO -> if (s.assessed) 1f else 0f
    }
}
