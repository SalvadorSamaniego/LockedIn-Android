package com.lockedin.app.handlers

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.db.Db
import com.lockedin.app.db.fields
import com.lockedin.app.db.int
import com.lockedin.app.db.listen
import com.lockedin.app.db.millis
import com.lockedin.app.db.str
import com.lockedin.app.models.Axis
import com.lockedin.app.models.AxisActivity
import com.lockedin.app.models.Badge
import com.lockedin.app.models.ChallengeInfo
import com.lockedin.app.models.ChallengeVisibility
import com.lockedin.app.models.Challenges
import com.lockedin.app.models.ForgottenAxis
import com.lockedin.app.models.Insights
import com.lockedin.app.models.Posts
import com.lockedin.app.models.PointsEvent
import com.lockedin.app.models.WeeklySummary
import com.lockedin.app.models.dayKey
import com.lockedin.app.models.localDate
import com.lockedin.app.models.makeHashtag
import com.lockedin.app.models.weekKey
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Banderas locales por cuenta: avisos descartados, resumen visto, insignias ya celebradas. */
object LocalFlags {
    private fun prefs() = Db.context.getSharedPreferences("banderas", Context.MODE_PRIVATE)
    private fun key(uid: String, name: String) = "$uid:$name"

    fun get(uid: String, name: String): String = prefs().getString(key(uid, name), "").orEmpty()
    fun set(uid: String, name: String, value: String) = prefs().edit().putString(key(uid, name), value).apply()
}

/**
 * Actividad del usuario por eje (avances, check-ins, sesiones de enfoque y logros publicados)
 * para el aviso de área olvidada y el resumen semanal.
 */
class InsightsViewModel : ViewModel() {
    private var entries by mutableStateOf<List<AxisActivity>>(emptyList())
    private var posts by mutableStateOf<List<AxisActivity>>(emptyList())
    private var points by mutableStateOf<List<PointsEvent>>(emptyList())
    var loaded by mutableStateOf(false)
        private set
    var creatingChallenge by mutableStateOf(false)
        private set

    /** Cambia al descartar un aviso o ver el resumen, para recalcular la vista. */
    var flagsVersion by mutableStateOf(0)
        private set

    val activity: List<AxisActivity> get() = entries + posts

    init {
        Session.current.uid?.let(::observe)
    }

    private fun observe(uid: String) {
        viewModelScope.launch {
            Db.userCol(uid, "axisEntries").listen().catch { }.collect { snapshot ->
                entries = snapshot.documents.mapNotNull { d ->
                    val data = d.fields()
                    val axis = Axis.orNull(data.str("eje")) ?: return@mapNotNull null
                    AxisActivity(axis, localDate(data.millis("createdAt") ?: System.currentTimeMillis()))
                }
                loaded = true
            }
        }
        viewModelScope.launch {
            Posts.byAuthor(uid).listen().catch { }.collect { snapshot ->
                posts = snapshot.documents.mapNotNull { d ->
                    val data = d.fields()
                    val axis = Axis.orNull(data.str("eje")) ?: return@mapNotNull null
                    AxisActivity(axis, localDate(data.millis("createdAt") ?: System.currentTimeMillis()))
                }
            }
        }
        viewModelScope.launch {
            Db.userCol(uid, "pointEvents").listen().catch { }.collect { snapshot ->
                points = snapshot.documents.map { d ->
                    val data = d.fields()
                    PointsEvent(data.int("puntos"), localDate(data.millis("createdAt") ?: System.currentTimeMillis()))
                }
            }
        }
    }

    // MARK: Área olvidada

    /** El aviso se oculta 7 días al tocar "Ahora no". */
    fun forgotten(): ForgottenAxis? {
        flagsVersion
        val uid = Session.current.uid ?: return null
        if (!loaded) return null
        val hiddenUntil = LocalFlags.get(uid, "olvidada")
        if (hiddenUntil.isNotEmpty() && hiddenUntil >= dayKey()) return null
        return Insights.forgottenAxis(activity, Session.current.profile?.createdAtMs)
    }

    fun dismissForgotten() {
        val uid = Session.current.uid ?: return
        LocalFlags.set(uid, "olvidada", dayKey(LocalDate.now().plusDays(7)))
        flagsVersion += 1
    }

    /** Crea un reto privado de 7 días en el eje olvidado. */
    fun startForgottenChallenge(forgotten: ForgottenAxis, onCreated: () -> Unit) {
        val actor = Session.current.actor ?: return
        val daily = DAILY.getValue(forgotten.axis)
        val name = "7 días de ${forgotten.axis.label}"
        creatingChallenge = true
        viewModelScope.launch {
            try {
                Challenges.create(actor, ChallengeInfo(name, makeHashtag(name), forgotten.axis, daily.detail, 7), ChallengeVisibility.PRIVADO)
                dismissForgotten()
                onCreated()
            } catch (e: Exception) {
                Alerts.show("No se pudo crear el reto", e.message ?: "Inténtalo de nuevo.")
            } finally {
                creatingChallenge = false
            }
        }
    }

    // MARK: Resumen semanal

    fun lastWeek(): WeeklySummary = Insights.weekly(activity, points)

    fun thisWeek(): WeeklySummary = Insights.weekly(activity, points, Insights.mondayOf(LocalDate.now()))

    /** La tarjeta del resumen aparece en Inicio hasta que se abre (una vez por semana). */
    fun summaryPending(): Boolean {
        flagsVersion
        val uid = Session.current.uid ?: return false
        return loaded && LocalFlags.get(uid, "resumen") != weekKey() && lastWeek().let { it.total > 0 || it.previousTotal > 0 }
    }

    fun markSummarySeen() {
        val uid = Session.current.uid ?: return
        LocalFlags.set(uid, "resumen", weekKey())
        flagsVersion += 1
    }
}

/** Insignias nuevas que todavía no se celebraron. La primera vez solo registra las ya ganadas. */
object BadgeCelebrations {
    fun newlyEarned(uid: String, earned: Set<Badge>): List<Badge> {
        val stored = LocalFlags.get(uid, "insignias")
        val seen = stored.split("|").filter { it.isNotEmpty() }.toSet()
        val now = earned.map { it.name }.toSet()
        if (now != seen) LocalFlags.set(uid, "insignias", (seen + now).joinToString("|").ifEmpty { "-" })
        if (stored.isEmpty()) return emptyList()
        return earned.filter { it.name !in seen }
    }
}
