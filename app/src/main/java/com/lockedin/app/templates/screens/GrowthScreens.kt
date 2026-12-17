package com.lockedin.app.templates.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.lockedin.app.auth.Session
import com.lockedin.app.handlers.*
import com.lockedin.app.models.*
import com.lockedin.app.models.Target
import com.lockedin.app.reminders.ReminderSettings
import com.lockedin.app.templates.DockSpacer
import com.lockedin.app.templates.ExploreSegment
import com.lockedin.app.templates.LocalNav
import com.lockedin.app.templates.ModerationSheet
import com.lockedin.app.templates.ProgressSegment
import com.lockedin.app.templates.components.*
import com.lockedin.app.templates.theme.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.platform.LocalView
import com.lockedin.app.reminders.FocusTimer
import com.lockedin.app.reminders.Reminders
import com.lockedin.app.templates.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// MARK: - Sesión de enfoque

/**
 * Cronómetro de enfoque (25 min por defecto). Sigue corriendo con la app cerrada: hay una cuenta
 * regresiva en las notificaciones y, al terminar, avance en el eje, racha y +10 puntos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    val state by Session.state.collectAsStateWithLifecycle()
    val session by FocusTimer.session.collectAsStateWithLifecycle()
    val result by FocusTimer.result.collectAsStateWithLifecycle()
    var minutes by rememberSaveable { mutableStateOf(25) }
    var axis by rememberSaveable { mutableStateOf(Axis.PROFESIONAL) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { FocusTimer.start(context, minutes, axis) }
    val stats = state.profile?.enfoque

    // Reloj de la pantalla; la sesión termina sola aunque la pantalla no esté abierta.
    LaunchedEffect(session) {
        while (session != null && session?.paused == false) {
            now = System.currentTimeMillis()
            if (FocusTimer.checkDue(context)) break
            delay(500)
        }
    }
    // Pantalla encendida mientras corre.
    val view = LocalView.current
    DisposableEffect(session?.paused, session != null) {
        view.keepScreenOn = session != null && session?.paused == false
        onDispose { view.keepScreenOn = false }
    }

    val current = session
    val total = current?.totalMs ?: minutes * 60_000L
    val remaining = current?.remaining(now) ?: total
    val progress = if (current == null) 0f else 1f - remaining.toFloat() / total
    val ringAxis = current?.axis ?: axis

    Column(Modifier.fillMaxSize()) {
        StackHeader("Sesión de enfoque", { nav.back() })
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val done = result
            if (done != null && current == null) {
                Column(Modifier.fillMaxWidth().card(R.card, C.accentDeep, C.accent).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = C.accentText, modifier = Modifier.size(40.dp))
                    Text("¡Sesión completa!", style = display(24.sp))
                    Text("${done.minutes} minutos de enfoque en ${done.axis.label}. +10 puntos y tu racha suma.", style = T.body, textAlign = TextAlign.Center)
                    PillButton("Otra sesión", { FocusTimer.clearResult() }, kind = PillKind.SECONDARY, height = 40.dp, full = false)
                }
            }

            Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(260.dp)) {
                    val stroke = 12.dp.toPx()
                    val inset = stroke / 2
                    val arc = Size(size.width - stroke, size.height - stroke)
                    drawArc(C.line, -90f, 360f, false, Offset(inset, inset), arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    if (progress > 0f) {
                        drawArc(ringAxis.tint, -90f, 360f * progress, false, Offset(inset, inset), arc, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatClock(remaining), style = display(56.sp), modifier = Modifier.semantics { contentDescription = "Quedan ${formatClock(remaining)}" })
                    Text(
                        when {
                            current == null -> "Listo para empezar"
                            current.paused -> "En pausa"
                            else -> "Locked In · ${current.axis.label}"
                        },
                        color = if (current?.paused == true) C.flame else C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (current == null) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldLabel("Duración")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FocusTimer.DURATIONS.forEach { m -> Chip("$m min", minutes == m, { minutes = m }) }
                    }
                    FieldLabel("¿En qué eje?", Modifier.padding(top = 6.dp))
                    AxisPicker(axis) { axis = it }
                }
                PillButton(
                    "Empezar",
                    {
                        if (android.os.Build.VERSION.SDK_INT >= 33 && !Reminders.hasPermission(context)) {
                            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            FocusTimer.start(context, minutes, axis)
                        }
                    },
                    icon = Icons.Rounded.PlayArrow,
                )
                Text("Deja el celular boca abajo. Si sales de la app, el cronómetro sigue y te avisamos al terminar.", style = T.muted, textAlign = TextAlign.Center)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (current.paused) {
                        PillButton("Reanudar", { FocusTimer.resume(context) }, Modifier.weight(1f), icon = Icons.Rounded.PlayArrow)
                    } else {
                        PillButton("Pausar", { FocusTimer.pause(context) }, Modifier.weight(1f), kind = PillKind.SECONDARY, icon = Icons.Rounded.Pause)
                    }
                    PillButton(
                        "Abandonar",
                        {
                            Alerts.confirm("¿Abandonar la sesión?", "No ganarás los puntos de esta sesión.", "Abandonar") { FocusTimer.cancel(context) }
                        },
                        Modifier.weight(1f), kind = PillKind.OUTLINE,
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusStat("${stats?.sesiones ?: 0}", "Sesiones", Modifier.weight(1f))
                FocusStat("${stats?.minutos ?: 0}", "Minutos", Modifier.weight(1f))
                FocusStat("+10", "Puntos por sesión", Modifier.weight(1f))
            }
            DockSpacer()
        }
    }
}

@Composable
private fun FocusStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.card(R.tile).padding(vertical = 14.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = display(22.sp))
        Text(label, color = C.muted, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

// MARK: - Resumen semanal

/** "Wrapped" de la semana pasada: 4 páginas deslizables y tarjeta para compartir. */
@Composable
fun WeeklySummaryScreen(vm: InsightsViewModel = viewModel()) {
    val nav = LocalNav.current
    val summary = vm.lastWeek()
    val pager = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    var sharing by remember { mutableStateOf(false) }
    LaunchedEffect(vm.loaded) { if (vm.loaded) vm.markSummarySeen() }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        StackHeader("Tu semana", { nav.back() }) {
            IconTap(Icons.Rounded.IosShare, "Compartir", { sharing = true }, size = 22.dp, modifier = Modifier.padding(end = 6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(4) { i ->
                Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (i <= pager.currentPage) C.text else C.line))
            }
        }
        if (!vm.loaded) {
            Loading()
            return@Column
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(
                Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> {
                        Eyebrow("Semana del ${summary.range}")
                        Text("Tu semana en Locked In", style = display(30.sp))
                        Text("${summary.total}", style = display(96.sp), color = C.accentText, lineHeight = 96.sp)
                        Text(if (summary.total == 1) "actividad registrada" else "actividades registradas", style = T.h2)
                        Text("Estuviste activo ${summary.activeDays} de 7 días y ganaste ${summary.points} puntos.", style = T.body)
                    }
                    1 -> {
                        val star = summary.star
                        Eyebrow("Tu área estrella")
                        if (star == null) {
                            Text("Sin área estrella esta vez", style = display(30.sp))
                            Text("Registra al menos un avance esta semana y aquí aparecerá el área donde más te moviste.", style = T.body)
                        } else {
                            IconCircle(star.icon, star.tint, 88.dp)
                            Text(star.label, style = display(44.sp), color = star.tint)
                            Text("${summary.perAxis[star] ?: 0} actividades. ${star.desc}", style = T.body)
                        }
                    }
                    2 -> {
                        Eyebrow("Contra la semana pasada")
                        Text(
                            when (val change = summary.change) {
                                null -> if (summary.total > 0) "¡Arrancaste!" else "Semana en pausa"
                                else -> if (change >= 0) "+$change%" else "$change%"
                            },
                            style = display(64.sp),
                            color = if ((summary.change ?: 0) >= 0) C.accentText else C.danger,
                        )
                        Text(summary.comparison, style = T.body)
                        AxisBarsMini(summary.perAxis, summary.previousPerAxis)
                        Text("↑ subió · ↓ bajó contra la semana anterior", style = T.muted)
                    }
                    else -> {
                        Eyebrow("Para esta semana")
                        val weakest = Axis.entries.minBy { summary.perAxis[it] ?: 0 }
                        Text("Dale una vuelta a ${weakest.label}", style = display(30.sp))
                        Text("Fue tu área con menos actividad. Un avance pequeño cuenta: ${DAILY.getValue(weakest).detail}", style = T.body)
                        PillButton("Compartir mi semana", { sharing = true }, icon = Icons.Rounded.IosShare)
                        PillButton("Ir a mis ejes", { nav.ejes() }, kind = PillKind.SECONDARY)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (pager.currentPage > 0) {
                PillButton("Atrás", { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, Modifier.weight(1f), kind = PillKind.SECONDARY)
            }
            PillButton(
                if (pager.currentPage < 3) "Siguiente" else "Listo",
                { if (pager.currentPage < 3) scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } else nav.back() },
                Modifier.weight(1f),
            )
        }
    }
    WeeklyShareDialog(sharing, summary) { sharing = false }
}
