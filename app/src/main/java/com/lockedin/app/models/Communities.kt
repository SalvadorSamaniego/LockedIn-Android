package com.lockedin.app.models

import com.lockedin.app.db.remote.AggregateSource
import com.lockedin.app.db.Db
import kotlinx.coroutines.tasks.await

data class Community(
    val id: String,
    val name: String,
    val hashtag: String,
    val axis: Axis,
    val description: String,
)

/** Catálogo fijo de comunidades. La membresía vive en `users/{uid}.comunidades`. */
val COMMUNITIES = listOf(
    Community("run", "Kilómetros que cuentan", "#5Ken30", Axis.FISICO, "Un paso, un kilómetro, una versión más fuerte."),
    Community("morning", "Mañanas en movimiento", "#ModoAM", Axis.FISICO, "Empieza el día con intención y energía."),
    Community("reading", "Lectores en movimiento", "#Lectura30", Axis.MENTAL, "Ideas compartidas, hábitos que se quedan."),
    Community("focus", "Una hora de enfoque", "#Enfoque60", Axis.MENTAL, "60 minutos al día para avanzar sin distracciones."),
    Community("community", "Vínculos intencionales", "#ConectarMejor", Axis.SOCIAL, "Presencia y conversaciones que fortalecen."),
    Community("makers", "Profesionales que construyen", "#ModoConstruir", Axis.PROFESIONAL, "Comparte progreso real con gente que también hace."),
    Community("savings", "Ahorro constante", "#Ahorro90", Axis.FINANCIERO, "Pequeños hábitos para una vida con más opciones."),
    Community("meditation", "Pausa consciente", "#MeditaciónDiaria", Axis.ESPIRITUAL, "Un espacio para volver al centro cada día."),
)

fun communityById(id: String?): Community? = COMMUNITIES.firstOrNull { it.id == id }

fun membersLabel(count: Int?): String =
    if (count == null) "…" else "${formatCount(count)} ${if (count == 1) "miembro" else "miembros"}"

object Communities {
    /** Miembros reales: perfiles públicos que incluyen la comunidad. */
    suspend fun memberCounts(): Map<String, Int> = COMMUNITIES.associate { community ->
        val snapshot = Db.profiles()
            .whereArrayContains("comunidades", community.id)
            .count()
            .get(AggregateSource.SERVER)
            .await()
        community.id to snapshot.count.toInt()
    }
}
