package com.lockedin.app.templates.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SportsMartialArts
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lockedin.app.models.Axis
import com.lockedin.app.models.Badge
import com.lockedin.app.models.BadgeStats
import com.lockedin.app.models.ES_MX
import com.lockedin.app.models.ForgottenAxis
import com.lockedin.app.models.MAX_PAUSE_DAYS
import com.lockedin.app.models.SelfAssessments
import com.lockedin.app.models.StreakPause
import com.lockedin.app.models.WeeklySummary
import com.lockedin.app.templates.theme.C
import com.lockedin.app.templates.theme.R
import com.lockedin.app.templates.theme.T
import com.lockedin.app.templates.theme.display
import com.lockedin.app.templates.theme.icon
import com.lockedin.app.templates.theme.tint
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// MARK: - Compartir como imagen

/**
 * Diálogo negro con una tarjeta 4:5 que se captura como imagen (racha, resumen semanal).
 * Mismo formato que la tarjeta de logros y la de la frase del día.
 */
@Composable
fun ShareCardDialog(
    visible: Boolean,
    textMessage: String,
    prefix: String,
    onClose: () -> Unit,
    card: @Composable BoxScope.() -> Unit,
) {
    if (!visible) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 5f)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .card(R.post, Color(0xFF0D1009), Color(0xFF2F3820)),
                content = card,
            )
            Column(Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = "Compartir imagen",
                    loading = sharing,
                    onClick = {
                        sharing = true
                        scope.launch {
                            try {
                                shareImage(context, layer.toImageBitmap().asAndroidBitmap(), prefix)
                            } catch (e: Exception) {
                                Alerts.show("No se pudo crear la imagen", "Puedes compartirlo como texto.")
                            } finally {
                                sharing = false
                            }
                        }
                    },
                )
                PillButton("Compartir como texto", { shareText(context, textMessage) }, kind = PillKind.SECONDARY)
                PillButton("Cerrar", onClose, kind = PillKind.GHOST, height = 44.dp)
            }
        }
    }
}

/** Encabezado de las tarjetas para compartir. */
@Composable
private fun ShareBrand() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LockedInLogo(28.dp)
        Text("LOCKED IN", color = C.white, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
    }
}

/** Rueda de los 6 ejes sin foto (se dibuja igual en la imagen). */
@Composable
fun WheelRings(percents: Map<Axis, Int>, size: Dp, stroke: Dp = 8.dp, center: @Composable () -> Unit = {}) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val width = stroke.toPx()
            val inset = width
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            Axis.entries.forEachIndexed { index, axis ->
                val start = -90f + index * 60f + 5f
                drawArc(C.line, start, 50f, false, Offset(inset, inset), arcSize, style = Stroke(width, cap = StrokeCap.Round))
                val pct = percents[axis] ?: 0
                if (pct > 0) drawArc(axis.tint, start, maxOf(50f * pct / 100f, 2f), false, Offset(inset, inset), arcSize, style = Stroke(width, cap = StrokeCap.Round))
            }
        }
        center()
    }
}

/** Racha + rueda + nivel, para presumir el avance. */
@Composable
fun StreakShareDialog(visible: Boolean, name: String, racha: Int, level: String, percents: Map<Axis, Int>, onClose: () -> Unit) {
    val best = percents.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    ShareCardDialog(
        visible = visible,
        textMessage = "Llevo $racha ${if (racha == 1) "día" else "días"} de racha en Locked In 🔥 Nivel $level. Seis ejes. Un propósito.",
        prefix = "racha",
        onClose = onClose,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width * 0.95f, size.height * 0.05f)
            drawCircle(C.flame.copy(alpha = 0.30f), radius = 90.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
            drawCircle(C.flame.copy(alpha = 0.15f), radius = 140.dp.toPx(), center = c, style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.matchParentSize().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
            ShareBrand()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WheelRings(percents, 112.dp, 7.dp) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = C.flame, modifier = Modifier.size(34.dp))
                }
                Column {
                    Text("$racha", style = display(64.sp), color = C.white, lineHeight = 64.sp)
                    Text(if (racha == 1) "día de racha" else "días de racha", color = C.flame, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, color = C.white, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Nivel $level" + (best?.let { " · Fuerte en ${it.label}" } ?: ""), color = C.accentText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                AxisLegend(percents)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("Seis ejes. Un propósito.", color = C.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AxisLegend(percents: Map<Axis, Int>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Axis.entries.forEach { axis ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(axis.tint))
                Text("${axis.label} ${percents[axis] ?: 0}%", color = C.muted, fontSize = 10.sp)
            }
        }
    }
}

/** Resumen semanal como imagen. */
@Composable
fun WeeklyShareDialog(visible: Boolean, summary: WeeklySummary, onClose: () -> Unit) {
    val star = summary.star
    ShareCardDialog(
        visible = visible,
        textMessage = "Mi semana en Locked In: ${summary.total} actividades en ${summary.activeDays} de 7 días" +
            (star?.let { ". Mi área estrella: ${it.label}" } ?: "") + ". ${summary.comparison}",
        prefix = "semana",
        onClose = onClose,
    ) {
        Column(Modifier.matchParentSize().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
            ShareBrand()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Eyebrow("Mi semana · ${summary.range}", C.accentText)
                Text("${summary.total}", style = display(64.sp), color = C.white, lineHeight = 64.sp)
                Text("actividades en ${summary.activeDays} de 7 días", color = C.accentText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (star != null) {
                    Text("Área estrella: ${star.label}", color = C.white, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                }
                Text(summary.comparison, color = C.muted, fontSize = 12.sp)
            }
            AxisBarsMini(summary.perAxis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text("Seis ejes. Un propósito.", color = C.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Barras horizontales por eje con el conteo de la semana. */
@Composable
fun AxisBarsMini(perAxis: Map<Axis, Int>, previous: Map<Axis, Int>? = null) {
    val max = maxOf(1, (perAxis.values + (previous?.values ?: emptyList())).maxOrNull() ?: 1)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Axis.entries.forEach { axis ->
            val count = perAxis[axis] ?: 0
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(axis.label, color = C.muted, fontSize = 11.sp, modifier = Modifier.width(74.dp))
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(C.line)) {
                    if (count > 0) Box(Modifier.fillMaxWidth(count.toFloat() / max).height(8.dp).clip(CircleShape).background(axis.tint))
                }
                val prev = previous?.get(axis)
                Text(
                    if (prev == null) "$count" else "$count${if (count > prev) " ↑" else if (count < prev) " ↓" else ""}",
                    color = C.text, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(34.dp),
                )
            }
        }
    }
}

// MARK: - Autoevaluación

/** "Del 1 al 10, ¿cómo estás en cada área?" — una fila por eje con su deslizador. */
@Composable
fun AssessmentSliders(values: Map<Axis, Int>, onChange: (Axis, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Axis.entries.forEach { axis ->
            val value = values[axis] ?: 5
            Column(Modifier.fillMaxWidth().card(R.tile).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(20.dp))
                    Text(axis.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("$value", style = display(22.sp), color = C.text)
                    Text("/10", color = C.faint, fontSize = 12.sp)
                }
                Slider(
                    value = value.toFloat(),
                    onValueChange = { onChange(axis, it.toInt().coerceIn(1, 10)) },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = C.white,
                        activeTrackColor = axis.tint,
                        inactiveTrackColor = C.line,
                        activeTickColor = Color.Transparent,
                        inactiveTickColor = Color.Transparent,
                    ),
                    modifier = Modifier.semantics { contentDescription = "${axis.label}: $value de 10" },
                )
            }
        }
    }
}

/** Hoja para hacer (o repetir) la autoevaluación desde el perfil. */
@Composable
fun SelfAssessmentSheet(visible: Boolean, current: SelfAssessments?, saving: Boolean, onDismiss: () -> Unit, onSave: (Map<Axis, Int>) -> Unit) {
    var values by remember(visible) {
        mutableStateOf(Axis.entries.associateWith { current?.actual?.value(it)?.takeIf { v -> v > 0 } ?: 5 })
    }
    FormSheet(visible, onDismiss, "Autoevaluación", if (current == null) "¿Cómo estás en cada área?" else "¿Cómo estás hoy?") {
        Text(
            if (current == null) "Del 1 al 10, sin pensarlo mucho. Es tu punto de partida: en un mes podrás ver cuánto cambiaste."
            else "Compárate con tu primera evaluación. Lo ideal es repetirla cada mes.",
            style = T.muted,
        )
        AssessmentSliders(values) { axis, v -> values = values + (axis to v) }
        PillButton("Guardar", { onSave(values) }, loading = saving)
    }
}

/** Primera evaluación contra la más reciente. */
@Composable
fun AssessmentCard(assessments: SelfAssessments?, onEvaluate: () -> Unit) {
    val f = DateTimeFormatter.ofPattern("d MMM yyyy", ES_MX)
    fun date(key: String) = runCatching { LocalDate.parse(key).format(f) }.getOrDefault(key)
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Autoevaluación", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        assessments == null -> "Califícate del 1 al 10 en cada área."
                        assessments.inicial.fecha == assessments.actual.fecha -> "Primera: ${date(assessments.inicial.fecha)}"
                        else -> "${date(assessments.inicial.fecha)} → ${date(assessments.actual.fecha)}"
                    },
                    style = T.muted,
                )
            }
            PillButton(if (assessments == null) "Empezar" else "Reevaluarme", onEvaluate, kind = PillKind.SECONDARY, height = 34.dp, full = false)
        }
        if (assessments != null) {
            Axis.entries.forEach { axis ->
                val first = assessments.inicial.value(axis)
                val now = assessments.actual.value(axis)
                val delta = now - first
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(18.dp))
                    Text(axis.label, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text("$first → $now", color = C.muted, fontSize = 13.sp)
                    Text(
                        when {
                            delta > 0 -> "+$delta"
                            delta < 0 -> "$delta"
                            else -> "="
                        },
                        color = when {
                            delta > 0 -> C.accentText
                            delta < 0 -> C.danger
                            else -> C.faint
                        },
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(30.dp),
                    )
                }
            }
        }
    }
}

// MARK: - Pausar racha

private val DATE_SHORT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES_MX)

fun pauseEndLabel(pausa: StreakPause): String =
    runCatching { LocalDate.parse(pausa.hasta).plusDays(1).format(DATE_SHORT) }.getOrDefault(pausa.hasta)

/** Congelar la racha por viaje o enfermedad. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PauseStreakSheet(
    visible: Boolean,
    racha: Int,
    pausa: StreakPause?,
    paused: Boolean,
    canPause: Boolean,
    saving: Boolean,
    onDismiss: () -> Unit,
    onPause: (Int) -> Unit,
    onResume: () -> Unit,
) {
    var days by remember(visible) { mutableStateOf(3) }
    val upcoming = pausa != null && !paused && pausa.desde > com.lockedin.app.models.dayKey()
    FormSheet(visible, onDismiss, "Congelar racha", if (paused || upcoming) "Tu racha está congelada" else "¿Te vas de viaje o te enfermaste?") {
        if ((paused || upcoming) && pausa != null) {
            Text("Tus $racha días quedan a salvo. Vuelves a contar el ${pauseEndLabel(pausa)}. Si registras algo mientras tanto, la racha sigue sumando.", style = T.body)
            PillButton("Terminar la pausa hoy", onResume, kind = PillKind.SECONDARY, loading = saving)
        } else if (!canPause) {
            Text("Ya usaste tu pausa de este mes. Se renueva el día 1. Mientras, el comodín semanal te salva un día suelto.", style = T.body)
            PillButton("Entendido", onDismiss, kind = PillKind.SECONDARY)
        } else {
            Text("Pausa tu racha hasta $MAX_PAUSE_DAYS días sin perder lo que llevas. Tienes una pausa al mes.", style = T.muted)
            FieldLabel("¿Cuántos días?")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 3, 5, 7).forEach { d -> Chip(if (d == 1) "1 día" else "$d días", days == d, { days = d }) }
            }
            Row(Modifier.fillMaxWidth().card(R.tile, C.surface2).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = C.navyText, modifier = Modifier.size(22.dp))
                Text("Tus $racha días de racha se congelan y nadie te los quita.", color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            PillButton("Congelar $days ${if (days == 1) "día" else "días"}", { onPause(days) }, loading = saving)
        }
    }
}

// MARK: - Insignias

val Badge.icon: ImageVector
    get() = when (this) {
        Badge.PRIMER_LOGRO -> Icons.Rounded.MilitaryTech
        Badge.PRIMER_RETO -> Icons.Rounded.Bolt
        Badge.RACHA_7 -> Icons.Rounded.LocalFireDepartment
        Badge.RACHA_21 -> Icons.Rounded.SportsMartialArts
        Badge.RACHA_30 -> Icons.Rounded.WorkspacePremium
        Badge.RACHA_100 -> Icons.Rounded.EmojiEvents
        Badge.PRIMERA_META -> Icons.Rounded.TrackChanges
        Badge.RETOS_10 -> Icons.Rounded.Bolt
        Badge.ENFOQUE -> Icons.Rounded.Timer
        Badge.ENFOQUE_10 -> Icons.Rounded.SelfImprovement
        Badge.AUTOCONOCIMIENTO -> Icons.Rounded.Psychology
    }

/** Cuadrícula de insignias; las bloqueadas muestran cuánto falta. */
@Composable
fun BadgesGrid(stats: BadgeStats, onTap: (Badge) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Badge.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { badge ->
                    val earned = badge.earned(stats)
                    Column(
                        Modifier.weight(1f).card(R.card, C.surface, if (earned) C.accent else C.line)
                            .clickable(role = Role.Button) { onTap(badge) }
                            .padding(vertical = 14.dp, horizontal = 8.dp)
                            .semantics(mergeDescendants = true) { stateDescription = if (earned) "Obtenida" else "Bloqueada" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(badge.icon, contentDescription = null, tint = if (earned) C.accentText else C.muted, modifier = Modifier.size(28.dp).alpha(if (earned) 1f else 0.25f))
                        Text(badge.title, color = if (earned) C.text else C.faint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        if (!earned) ProgressBar((badge.progress(stats) * 100).toInt(), C.muted, Modifier.fillMaxWidth(0.7f), 3.dp)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Detalle de una insignia: cómo se gana y cuánto falta. */
@Composable
fun BadgeDetailSheet(badge: Badge?, stats: BadgeStats, celebrate: Boolean = false, onDismiss: () -> Unit) {
    if (badge == null) return
    val earned = badge.earned(stats)
    FormSheet(true, onDismiss, if (celebrate) "¡Nueva insignia!" else "Insignia", badge.title) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(if (earned) C.accentDeep else C.surface2)
                    .border(2.dp, if (earned) C.accent else C.line, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(badge.icon, contentDescription = null, tint = if (earned) C.accentText else C.muted, modifier = Modifier.size(48.dp).alpha(if (earned) 1f else 0.35f))
            }
        }
        Text(badge.detail, style = T.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        if (earned) {
            Text(if (celebrate) "La acabas de ganar. Sigue así." else "Ya es tuya.", color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        } else {
            ProgressBar((badge.progress(stats) * 100).toInt())
            Text("Vas en ${(badge.progress(stats) * 100).toInt()}%.", style = T.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        PillButton(if (celebrate) "¡Vamos!" else "Cerrar", onDismiss, kind = if (celebrate) PillKind.PRIMARY else PillKind.SECONDARY)
    }
}

// MARK: - Tarjetas de Inicio

/** "Llevas 3 semanas sin nada de Social, ¿probamos un reto de 7 días?" */
@Composable
fun ForgottenAxisCard(forgotten: ForgottenAxis, creating: Boolean, onStart: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val axis = forgotten.axis
    Column(modifier.fillMaxWidth().card(R.card, C.surface, axis.tint.copy(alpha = 0.6f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            IconCircle(axis.icon, axis.tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow("Área olvidada · ${axis.label}", axis.tint)
                Text(forgotten.message, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onDismiss).semantics { contentDescription = "Ahora no" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = C.faint, modifier = Modifier.size(16.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Empezar reto de 7 días", onStart, Modifier.weight(1f), height = 38.dp, loading = creating)
            PillButton("Ahora no", onDismiss, kind = PillKind.GHOST, height = 38.dp, full = false)
        }
    }
}

/** Invitación al resumen de la semana pasada. */
@Composable
fun WeeklySummaryTeaser(summary: WeeklySummary, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().card(R.card, C.accentDeep, C.accent).clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconCircle(Icons.Rounded.Insights, C.accentText, background = Color(0xFF2A331A))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Eyebrow("Tu semana · ${summary.range}")
            Text("${summary.total} actividades" + (summary.star?.let { " · Estrella: ${it.label}" } ?: ""), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Mira tu resumen y compáralo con la semana pasada.", style = T.muted)
        }
    }
}

/** Acceso a la sesión de enfoque (muestra el tiempo si hay una corriendo). */
@Composable
fun FocusTeaser(running: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().card(R.card, C.surface, if (running != null) C.navyText else C.line).clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconCircle(Icons.Rounded.Timer, C.navyText)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Eyebrow(if (running != null) "Sesión en curso" else "Modo Locked In", C.navyText)
            Text(if (running != null) "Quedan $running" else "Sesión de enfoque · 25 min", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(if (running != null) "Toca para volver al cronómetro." else "Trabaja o estudia sin distracciones y gana +10 puntos.", style = T.muted)
        }
    }
}

/** mm:ss */
fun formatClock(ms: Long): String {
    val total = (ms + 999) / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

// MARK: - Cuadrícula de publicaciones (perfil tipo Instagram)

/** Pestañas del perfil. */
enum class ProfileSection(val label: String) { PUBLICACIONES("Publicaciones"), PROGRESO("Progreso") }

/**
 * Filas de 3 cuadros con las publicaciones: la foto si tiene, o el arte del eje con el texto.
 * [onAdd] agrega un primer cuadro "+" para publicar (solo en mi perfil).
 */
fun androidx.compose.foundation.lazy.LazyListScope.postGridItems(
    posts: List<com.lockedin.app.models.FeedPost>,
    onOpen: (String) -> Unit,
    onAdd: (() -> Unit)? = null,
) {
    val cells: List<com.lockedin.app.models.FeedPost?> = (if (onAdd != null) listOf(null) else emptyList<com.lockedin.app.models.FeedPost?>()) + posts
    val rows = cells.chunked(3)
    items(rows.size, key = { "grid-$it-${rows[it].firstOrNull()?.id ?: "nuevo"}" }) { index ->
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            rows[index].forEach { post ->
                Box(Modifier.weight(1f).aspectRatio(1f)) {
                    if (post == null) AddPostTile(onAdd ?: {}) else PostTile(post) { onOpen(post.id) }
                }
            }
            repeat(3 - rows[index].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun AddPostTile(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.surface).border(1.dp, C.line).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Publicar" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(C.accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = C.white, modifier = Modifier.size(22.dp))
        }
        Text("Publicar", color = C.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PostTile(post: com.lockedin.app.models.FeedPost, onClick: () -> Unit) {
    val axis = Axis.of(post.eje)
    Box(
        Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Logro de ${axis.label}: ${post.text.take(60)}" },
    ) {
        if (post.imageUrl.isNotEmpty()) {
            coil.compose.AsyncImage(
                model = post.imageUrl, contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().background(C.surface2),
            )
        } else {
            Column(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(axis.tint.copy(alpha = 0.35f), Color(0xFF0B0D0A)))).padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(16.dp))
                Text(
                    post.stat.ifEmpty { post.text }, color = C.white, fontSize = if (post.stat.isNotEmpty()) 18.sp else 11.sp,
                    fontWeight = FontWeight.Bold, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        if (post.likes > 0) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(5.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = C.white, modifier = Modifier.size(10.dp))
                Text("${post.likes}", color = C.white, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
