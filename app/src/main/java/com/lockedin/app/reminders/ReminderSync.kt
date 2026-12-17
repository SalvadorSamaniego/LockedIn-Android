package com.lockedin.app.reminders

import android.content.Context
import com.lockedin.app.auth.Session
import com.lockedin.app.handlers.DAILY
import com.lockedin.app.handlers.dailyAxisFor
import com.lockedin.app.db.listen
import com.lockedin.app.models.Challenges
import com.lockedin.app.models.effectiveStreak
import com.lockedin.app.models.mapMyChallenge
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * Mantiene el aviso diario programado con la racha y los retos pendientes de hoy
 * (antes: el componente ReminderSync). Se colecta mientras haya sesión.
 */
private data class ReminderInput(val settings: ReminderSettings?, val racha: Int, val pending: List<String>, val daily: DailyReminder)

object ReminderSync {
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun pendingChallenges(): Flow<List<String>> =
        Session.state.map { it.uid }.distinctUntilChanged().flatMapLatest { uid ->
            if (uid == null) emptyFlow()
            else Challenges.mine(uid).listen()
                .map { snapshot ->
                    snapshot.documents
                        .map { mapMyChallenge(it.id, it.data ?: emptyMap()) }
                        .filter { !it.doneToday && !it.finished }
                        .map { it.hashtag.ifEmpty { it.name } }
                }
                .catch { emit(emptyList()) }
        }

    suspend fun run(context: Context) {
        combine(Session.state, pendingChallenges()) { state, pending ->
            val profile = state.profile
            val axis = dailyAxisFor(profile)
            ReminderInput(
                settings = profile?.recordatorio,
                racha = effectiveStreak(profile),
                pending = pending,
                daily = DailyReminder(axis.label, DAILY.getValue(axis).title, profile?.retoDelDia.orEmpty()),
            )
        }
            .distinctUntilChanged()
            .collect { input ->
                Reminders.sync(
                    context.applicationContext,
                    input.settings,
                    Reminders.content(input.racha, input.pending, input.daily.title),
                    input.daily,
                )
            }
    }
}
