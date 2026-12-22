package com.lockedin.app.models

import com.lockedin.app.db.remote.FieldValue
import com.lockedin.app.db.remote.Query
import com.lockedin.app.db.Db
import com.lockedin.app.db.str
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import kotlin.math.roundToInt

enum class GoalVisibility(val label: String) { PUBLICA("Pública"), PRIVADA("Privada") }

data class GoalStep(val id: String, val label: String, val done: Boolean)

data class Goal(
    val id: String,
    val name: String,
    val axis: Axis,
    /** DD/MM/AAAA, como lo guarda la versión Expo. */
    val deadline: String,
    val visibility: GoalVisibility,
    val steps: List<GoalStep>,
) {
    val doneSteps get() = steps.count { it.done }
    val progress get() = (doneSteps.toDouble() / maxOf(steps.size, 1) * 100).roundToInt()
    val completed get() = steps.all { it.done }
}

private val INPUT_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
private val LABEL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", ES_MX)

fun dateInputValue(date: LocalDate): String = date.format(INPUT_FORMAT)

fun dateAfter(days: Long): LocalDate = LocalDate.now().plusDays(days)

fun deadlineLabel(value: String): String =
    runCatching { LocalDate.parse(value, INPUT_FORMAT).format(LABEL_FORMAT) }.getOrDefault(value)

/** Fecha DD/MM/AAAA válida y de hoy en adelante; si no, null. */
fun parseFutureDate(value: String): LocalDate? {
    val date = runCatching { LocalDate.parse(value.trim(), INPUT_FORMAT) }.getOrNull() ?: return null
    return if (date.isBefore(LocalDate.now())) null else date
}

@Suppress("UNCHECKED_CAST")
fun mapGoal(id: String, data: Map<String, Any?>): Goal {
    val steps = (data["steps"] as? List<Map<String, Any?>>).orEmpty().map {
        GoalStep(id = it.str("id"), label = it.str("label"), done = it["done"] == true)
    }
    return Goal(
        id = id,
        name = data.str("name"),
        axis = Axis.of(data.str("axis")),
        deadline = data.str("deadline"),
        visibility = if (data["visibility"] == "Privada") GoalVisibility.PRIVADA else GoalVisibility.PUBLICA,
        steps = steps,
    )
}

private fun stepsData(steps: List<GoalStep>) = steps.map { mapOf("id" to it.id, "label" to it.label, "done" to it.done) }

object Goals {
    fun mine(uid: String): Query = Db.userCol(uid, "goals")

    suspend fun create(uid: String, name: String, axis: Axis, deadline: LocalDate, visibility: GoalVisibility, steps: List<String>) {
        val now = System.currentTimeMillis()
        Db.userCol(uid, "goals").add(
            mapOf(
                "name" to name.trim(),
                "axis" to axis.label,
                "deadline" to dateInputValue(deadline),
                "visibility" to visibility.label,
                "steps" to steps.mapIndexed { index, label -> mapOf("id" to "step-$now-$index", "label" to label, "done" to false) },
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun saveSteps(uid: String, goalId: String, steps: List<GoalStep>) {
        Db.userCol(uid, "goals").document(goalId).update("steps", stepsData(steps)).await()
    }
}
