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
import com.lockedin.app.templates.DockSpacer
import com.lockedin.app.templates.ExploreSegment
import com.lockedin.app.templates.LocalNav
import com.lockedin.app.templates.ModerationSheet
import com.lockedin.app.templates.ProgressSegment
import com.lockedin.app.templates.components.*
import com.lockedin.app.templates.theme.*

/** Forma expresiva de cada eje (las mismas del canvas). */
private val Axis.shape: ExpressiveShape
    get() = when (this) {
        Axis.FISICO -> ExprShapes.cookie
        Axis.MENTAL -> ExprShapes.flower
        Axis.SOCIAL -> ExprShapes.clover
        Axis.PROFESIONAL -> ExprShapes.gem
        Axis.FINANCIERO -> ExprShapes.sunny
        Axis.ESPIRITUAL -> ExprShapes.puffy
    }

/** "LOCKED IN" con el candado verde. */
@Composable
private fun Wordmark(size: Int = 30) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((size * 0.2f).dp)) {
        Text("LOCKED IN", style = display(size.sp), letterSpacing = (-0.5).sp)
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = C.accent, modifier = Modifier.size((size * 0.85f).dp))
    }
}

/**
 * Los 6 ejes alrededor del propósito: cada forma aparece con rebote, flota y gira lento.
 * Posiciones en dp desde el centro (x, y, tamaño), como en el canvas.
 */
@Composable
private fun AxesHero(compact: Boolean) {
    val k = if (compact) 0.8f else 1f
    val height = if (compact) 150.dp else 190.dp
    val spots = listOf(
        Triple(Axis.FISICO, -92f to -38f, 56f),
        Triple(Axis.MENTAL, 92f to -40f, 56f),
        Triple(Axis.SOCIAL, -118f to 36f, 50f),
        Triple(Axis.PROFESIONAL, 118f to 34f, 50f),
        Triple(Axis.FINANCIERO, -52f to 66f, 46f),
        Triple(Axis.ESPIRITUAL, 54f to 68f, 46f),
    )
    Box(Modifier.fillMaxWidth().height(height).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // Propósito al centro.
        HeroShape(0, 0f, 0f, 76f, C.accent, ExprShapes.cookie, Icons.Rounded.TrackChanges, C.white)
        spots.forEachIndexed { i, (axis, pos, size) ->
            HeroShape(i + 1, pos.first, pos.second * k, size, axis.container, axis.shape, axis.icon, axis.tint)
        }
    }
}

@Composable
private fun HeroShape(index: Int, x: Float, y: Float, size: Float, color: Color, shape: ExpressiveShape, icon: ImageVector, tint: Color) {
    Box(
        Modifier.offset(x.dp, y.dp).size(size.dp).springIn(index + 1, fromScale = 0.3f).floating(delayMs = index * 350),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().slowSpin(16_000 + index * 2_000, reverse = index % 2 == 1).clip(shape).background(color))
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.42f).dp))
    }
}

@Composable
fun LoginScreen(vm: LoginViewModel = viewModel()) {
    var accepted by rememberSaveable { mutableStateOf(false) }
    val registering = vm.isRegistering
    Column(
        Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Encabezado: en Regístrate hay flecha para volver a Entrar.
        Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).springIn(0), contentAlignment = Alignment.Center) {
            if (registering) {
                Box(Modifier.align(Alignment.CenterStart)) { BackCircle(vm::toggleMode) }
                Wordmark(22)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 12.dp)) {
                    Wordmark(30)
                    Text("COMPROMETIDO CON TU SIGUIENTE NIVEL", color = C.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, textAlign = TextAlign.Center)
                }
            }
        }

        AxesHero(compact = registering)

        AnimatedContent(registering, transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() }, label = "authTitle") { reg ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (reg) "Empieza hoy" else "Bienvenido de nuevo", color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(if (reg) "Crea tu cuenta." else "Vuelve a enfocarte.", style = display(34.sp))
                Text("Tu propósito al centro. Seis ejes en movimiento.", color = C.muted, fontSize = 15.sp)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnimatedVisibility(registering, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                FieldBox("Nombre", vm.name, { vm.name = it }, "Tu nombre")
            }
            FieldBox("Email", vm.email, { vm.email = it }, "tu@correo.com", keyboardType = KeyboardType.Email, modifier = Modifier.springIn(3))
            FieldBox("Contraseña", vm.password, { vm.password = it }, if (registering) "Mínimo 8 caracteres" else "Tu contraseña", password = true, modifier = Modifier.springIn(4))
            AnimatedVisibility(registering, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                FieldBox("Confirmar contraseña", vm.confirmPassword, { vm.confirmPassword = it }, "Repite tu contraseña", password = true)
            }
        }

        AnimatedVisibility(registering, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            // Términos: el botón Crear cuenta se activa al aceptarlos.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(R.tile)).clickable(role = Role.Checkbox) { accepted = !accepted }
                    .semantics { selected = accepted }.padding(vertical = 6.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CheckCircle(accepted, 24.dp)
                Text(
                    buildAnnotatedString {
                        append("Acepto los ")
                        withStyle(SpanStyle(color = C.accentText, fontWeight = FontWeight.Bold)) { append("términos") }
                        append(" y el ")
                        withStyle(SpanStyle(color = C.accentText, fontWeight = FontWeight.Bold)) { append("aviso de privacidad") }
                    },
                    color = C.muted, fontSize = 14.sp,
                )
            }
        }

        AnimatedVisibility(vm.error.isNotEmpty()) { Text(vm.error, color = C.danger, fontSize = 13.sp) }

        PillButton(
            if (registering) "Crear cuenta" else "Entrar", vm::submit, height = 56.dp, loading = vm.submitting,
            enabled = !registering || accepted, icon = Icons.AutoMirrored.Rounded.ArrowForward, modifier = Modifier.springIn(5),
        )

        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            Text(if (registering) "¿Ya tienes una cuenta?" else "¿Nuevo en Locked In?", color = C.muted, fontSize = 15.sp)
            Text(
                if (registering) "Entrar" else "Crear cuenta", color = C.accentText, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.tap(onClick = vm::toggleMode),
            )
        }
        Text(
            "SEIS EJES. UN PROPÓSITO. TODOS LOS DÍAS.", color = C.faint, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        )
    }
}

@Composable
fun BienvenidaScreen(vm: WelcomeViewModel = viewModel()) {
    val context = LocalContext.current
    // Con o sin permiso, la bienvenida termina; sin permiso la frase solo no llegará al celular.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.next() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vm.step == 0) {
                LockedInLogo(28.dp)
            } else {
                Row(Modifier.tap(onClick = vm::back).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = C.text)
                    Text("Atrás", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.weight(1f))
            Text("Omitir", color = C.muted, fontSize = 15.sp, modifier = Modifier.tap(enabled = !vm.saving) { vm.finish(skip = true) }.padding(10.dp))
        }

        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WelcomeViewModel.STEPS.forEachIndexed { index, label ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(if (index <= vm.step) C.text else C.line))
                    Text(label, color = if (index == vm.step) C.text else C.faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp).padding(top = 8.dp)) {
            when (vm.step) {
                0 -> PurposeStep(vm)
                1 -> AxesStep(vm)
                2 -> EvaluationStep(vm)
                3 -> CommunitiesStep(vm)
                else -> WakeStep(vm)
            }
        }

        Divider()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (vm.step == 1 && vm.focus.isEmpty()) Text("Elige al menos un eje para continuar.", style = T.muted)
            val label = when {
                vm.saving -> "Guardando…"
                vm.step == 3 && vm.communities.isNotEmpty() -> "Unirme y continuar (${vm.communities.size})"
                vm.step < WelcomeViewModel.STEPS.lastIndex -> "Continuar"
                else -> "Empezar"
            }
            PillButton(label, {
                // En el último paso se pide el permiso de notificaciones para la frase de la mañana.
                if (vm.step == WelcomeViewModel.STEPS.lastIndex && needsNotificationPermission(context)) {
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    vm.next()
                }
            }, height = 52.dp, enabled = vm.canContinue && !vm.saving)
        }
    }
}

@Composable
private fun Intro(eyebrow: String, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow(eyebrow)
        Text(title, style = display(28.sp))
        Text(body, color = C.muted, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

@Composable
private fun PurposeStep(vm: WelcomeViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Intro(
            if (vm.firstName.isEmpty()) "Bienvenido" else "Bienvenido, ${vm.firstName}",
            "¿Para qué te estás construyendo?",
            "Tu propósito es el centro. Todo lo que hagas en tus seis ejes gira alrededor de él.",
        )
        Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = C.accentText, modifier = Modifier.size(16.dp))
                Text("MI PROPÓSITO", color = C.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            BasicTextField(
                value = vm.proposito,
                onValueChange = { vm.proposito = it.take(120) },
                textStyle = TextStyle(color = C.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp),
                cursorBrush = SolidColor(C.accentText),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                decorationBox = { inner ->
                    Box {
                        if (vm.proposito.isEmpty()) Text("Escríbelo en una frase…", color = C.faint, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        inner()
                    }
                },
            )
            Text("${vm.proposito.length}/120", color = C.faint, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("¿Sin ideas? Empieza con una de estas:", color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            WelcomeViewModel.PURPOSE_IDEAS.forEach { idea ->
                val on = vm.proposito == idea
                Text(
                    idea, color = if (on) C.accentText else C.text, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().card(R.tile, if (on) C.accentDeep else C.surface, if (on) C.accent else C.line)
                        .tap { vm.proposito = idea }.padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun AxesStep(vm: WelcomeViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Intro(
            "Tus 6 ejes", "¿Dónde quieres enfocarte primero?",
            "Elige hasta ${WelcomeViewModel.MAX_FOCUS}. Tu reto del día saldrá de estos ejes; los demás siguen ahí cuando los necesites.",
        )
        Axis.entries.chunked(2).forEach { pair ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { axis ->
                    val on = axis in vm.focus
                    val disabled = !on && vm.focus.size >= WelcomeViewModel.MAX_FOCUS
                    Column(
                        Modifier.weight(1f).fillMaxHeight().alpha(if (disabled) 0.45f else 1f)
                            .card(R.card, if (on) C.accentDeep else C.surface, if (on) C.accent else C.line)
                            .tap { vm.toggleFocus(axis) }.semantics { selected = on }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.weight(1f))
                            CheckCircle(on, 22.dp)
                        }
                        Text(axis.label, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(axis.desc, color = C.muted, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Text(
            "${vm.focus.size}/${WelcomeViewModel.MAX_FOCUS} elegidos", color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun EvaluationStep(vm: WelcomeViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Intro(
            "Tu punto de partida",
            "¿Cómo estás hoy en cada área?",
            "Del 1 al 10, sin pensarlo mucho. Es tu punto de partida: en un mes podrás ver cuánto cambiaste.",
        )
        AssessmentSliders(vm.evaluation, vm::setEvaluation)
    }
}

@Composable
private fun CommunitiesStep(vm: WelcomeViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Intro("No avances solo", "Únete a tus primeras comunidades", "Gente que trabaja en lo mismo que tú. Puedes cambiarlas cuando quieras desde Explorar.")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.suggestedCommunities.forEach { c ->
                val on = c.id in vm.communities
                Row(
                    Modifier.fillMaxWidth().card(R.tile, if (on) C.accentDeep else C.surface, if (on) C.accent else C.line)
                        .tap { vm.toggleCommunity(c.id) }.semantics { selected = on }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconCircle(c.axis.icon, c.axis.tint, size = 40.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(c.name, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(c.hashtag + if (c.axis in vm.focus) " · Para tu enfoque" else "", color = C.muted, fontSize = 12.sp)
                    }
                    CheckCircle(on)
                }
            }
        }
    }
}

private fun needsNotificationPermission(context: android.content.Context): Boolean =
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        !com.lockedin.app.reminders.Reminders.hasPermission(context)

private fun wakeLabel(hora: Int, minuto: Int): String =
    "${if (hora % 12 == 0) 12 else hora % 12}:${"%02d".format(minuto)} ${if (hora < 12) "a. m." else "p. m."}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WakeStep(vm: WelcomeViewModel) {
    val preview = remember { DailyQuotes.forDate() }
    val time = vm.wake ?: (com.lockedin.app.reminders.DEFAULT_MORNING.hora to com.lockedin.app.reminders.DEFAULT_MORNING.minuto)
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Intro("Tu frase de cada mañana", "¿A qué hora despiertas?", "A esa hora te llegará al celular la frase del día. Puedes cambiarla o apagarla después en Ajustes.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WelcomeViewModel.WAKE_TIMES.forEach { (h, m) ->
                Chip(wakeLabel(h, m), vm.wake == (h to m), { vm.wake = h to m })
            }
        }
        if (vm.wake == null) Text("Si no eliges, te llegará a las 7:00 a. m.", style = T.muted)
        // Vista previa de cómo se ve la notificación.
        Row(Modifier.fillMaxWidth().card(R.card).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(C.surface2), contentAlignment = Alignment.Center) { LockedInLogo(26.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row {
                    Text("Locked In", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(wakeLabel(time.first, time.second), color = C.muted, fontSize = 12.sp)
                }
                Text("Tu frase de hoy · ${preview.category.label}", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(preview.text, color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
