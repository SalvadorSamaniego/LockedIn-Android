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

@Composable
fun LoginScreen(vm: LoginViewModel = viewModel()) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(if (vm.isRegistering) 22.dp else 28.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(C.surface).border(1.dp, C.line, CircleShape), contentAlignment = Alignment.Center) {
                LockedInLogo(72.dp)
            }
            Text("LOCKED IN", style = display(22.sp), letterSpacing = 6.sp)
            Text("COMPROMETIDO CON TU SIGUIENTE NIVEL", color = C.faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, textAlign = TextAlign.Center)
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow(if (vm.isRegistering) "Empieza hoy" else "Bienvenido de nuevo")
            Text(if (vm.isRegistering) "Crea tu cuenta." else "Vuelve a enfocarte.", style = display(30.sp))
            Text("Tu propósito al centro. Seis ejes en movimiento.", color = C.muted, fontSize = 14.sp)
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (vm.isRegistering) FieldBox("Nombre", vm.name, { vm.name = it }, "Tu nombre")
            FieldBox("Email", vm.email, { vm.email = it }, "tu@email.com", keyboardType = KeyboardType.Email)
            FieldBox("Contraseña", vm.password, { vm.password = it }, "••••••••", password = true)
            if (vm.isRegistering) FieldBox("Confirmar contraseña", vm.confirmPassword, { vm.confirmPassword = it }, "••••••••", password = true)
        }

        if (vm.error.isNotEmpty()) Text(vm.error, color = C.danger, fontSize = 13.sp)

        PillButton(if (vm.isRegistering) "Crear cuenta" else "Entrar", vm::submit, height = 52.dp, loading = vm.submitting)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            Text(if (vm.isRegistering) "¿Ya tienes una cuenta?" else "¿Nuevo en Locked In?", color = C.muted, fontSize = 14.sp)
            Text(
                if (vm.isRegistering) "Entrar" else "Crear cuenta", color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.tap(onClick = vm::toggleMode),
            )
        }
        Text(
            "SEIS EJES. UN PROPÓSITO. TODOS LOS DÍAS.", color = C.faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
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
