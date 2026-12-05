package com.lockedin.app.models

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val ES_MX: Locale = Locale.forLanguageTag("es-MX")

/**
 * Los 6 ejes alrededor del Propósito. Fuente única para toda la app.
 * [label] es el valor que se guarda en Firestore ('Físico', 'Mental', …) y [key] la llave en `ejes`.
 * [color] es el color de marca del eje y [accent] el de las etiquetas de retos, metas y comunidades.
 */
enum class Axis(
    val label: String,
    val key: String,
    val ico: String,
    val color: Long,
    val accent: Long,
    val sub: String,
    val desc: String,
) {
    FISICO("Físico", "fisico", "🏃", 0xFF4F5A2A, 0xFF4F5A2A, "En movimiento", "Tu cuerpo es tu herramienta. Sin energía física no hay disciplina ni logros."),
    MENTAL("Mental", "mental", "🧠", 0xFF25324C, 0xFF25324C, "Más enfoque", "Controla tu mente antes de que ella te controle. Aquí vive la procrastinación."),
    SOCIAL("Social", "social", "🤝", 0xFF4F5A2A, 0xFF4F5A2A, "Con mi gente", "Las relaciones que cultivas dicen exactamente quién eres."),
    PROFESIONAL("Profesional", "profesional", "💼", 0xFF25324C, 0xFF25324C, "Construyendo", "Vuélvete muy bueno en algo. El progreso se mide contra tu propio ayer."),
    FINANCIERO("Financiero", "financiero", "💰", 0xFF25324C, 0xFF25324C, "Mejores hábitos", "No se trata de ser rico. Se trata de no depender de nadie."),
    ESPIRITUAL("Espiritual", "espiritual", "✦", 0xFF4F5A2A, 0xFF69743A, "Más presente", "Sin esto, el éxito en todo lo demás sabe vacío.");

    val isNavy: Boolean get() = color == 0xFF25324C

    companion object {
        /** Igual que `axisMeta`: si el nombre no existe, regresa Mental. */
        fun of(label: String?): Axis = entries.firstOrNull { it.label == label } ?: MENTAL
        fun orNull(label: String?): Axis? = entries.firstOrNull { it.label == label }
    }
}

data class Level(val name: String, val points: Int)

val LEVELS = listOf(
    Level("Principiante", 0),
    Level("Comprometido", 100),
    Level("Constante", 500),
    Level("Elite", 1500),
    Level("Locked In", 3000),
)

fun levelFor(points: Int): Level = LEVELS.lastOrNull { points >= it.points } ?: LEVELS.first()

const val DEFAULT_PURPOSE = "Construirme para construir algo grande."

fun timeAgo(ms: Long): String {
    if (ms <= 0) return "ahora"
    val s = maxOf(0L, (System.currentTimeMillis() - ms) / 1000)
    if (s < 60) return "ahora"
    val m = s / 60
    if (m < 60) return "hace $m min"
    val h = m / 60
    if (h < 24) return "hace $h h"
    val d = h / 24
    if (d < 7) return "hace $d d"
    return SimpleDateFormat("d MMM", ES_MX).format(Date(ms))
}

fun formatCount(count: Int): String = NumberFormat.getIntegerInstance(ES_MX).format(count)

/** Minúsculas y sin acentos, para que "jose" encuentre a "José". */
fun normalizeSearch(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(ES_MX)
        .trim()
