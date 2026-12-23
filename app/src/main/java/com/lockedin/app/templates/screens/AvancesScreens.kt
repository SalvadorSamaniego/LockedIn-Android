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

// MARK: - Avances (Metas · Retos · 6 Ejes)

@Composable
fun AvancesScreen() {
    val nav = LocalNav.current
    val goals: GoalsViewModel = viewModel()
    val challenges: ChallengesViewModel = viewModel(key = "avances-retos")
    val axes: AxesViewModel = viewModel()

    LaunchedEffect(nav.openGoalForm, nav.openChallengeForm) {
        if (nav.openGoalForm) { nav.openGoalForm = false; goals.createOpen = true }
        if (nav.openChallengeForm) { nav.openChallengeForm = false; challenges.createOpen = true }
    }

    Column(Modifier.fillMaxSize()) {
        UnderlineTabs(ProgressSegment.entries, nav.progress, { it.label }, { nav.progress = it }, Modifier.padding(top = 6.dp))
        Box(Modifier.weight(1f)) {
            when (nav.progress) {
                ProgressSegment.METAS -> GoalsTab(goals)
                ProgressSegment.RETOS -> ChallengesTab(challenges)
                ProgressSegment.EJES -> AxesTab(axes)
            }
        }
    }
    GoalForm(goals)
    ChallengeForm(challenges) { id -> nav.reto(id, nuevo = true) }
    AxisProgressSheet(axes)
    AchievementShareModal(challenges.checkIns.achievement) { challenges.checkIns.achievement = null }
}

@Composable
private fun HeaderRow(eyebrow: String, title: String, action: String, onAction: () -> Unit) {
    Row(verticalAlignment = Alignment.Bottom) {
        ScreenTitle(eyebrow, title, Modifier.weight(1f))
        PillButton(action, onAction, kind = PillKind.SECONDARY, height = 40.dp, full = false, icon = Icons.Rounded.Add)
    }
}

// MARK: Metas

@Composable
private fun GoalsTab(vm: GoalsViewModel) {
    val state by Session.state.collectAsStateWithLifecycle()
    val profile = state.profile
    val racha = effectiveStreak(profile)
    val list = vm.visibleGoals

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item { HeaderRow("Un paso a la vez", "Mis Metas", "Nueva meta") { vm.createOpen = true } }
            item {
                Row(Modifier.fillMaxWidth().card().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconCircle(Icons.Rounded.LocalFireDepartment, C.flame, background = Color(0xFFFFDCC4))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Racha activa", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = C.muted, modifier = Modifier.size(14.dp))
                            Text(
                                when {
                                    rachaEnRiesgo(profile) -> "Ayer no registraste nada: cumple hoy y tu comodín salva la racha"
                                    comodinDisponible(profile) -> "Comodín de la semana disponible"
                                    else -> "La constancia construye resultados"
                                },
                                style = T.muted,
                            )
                        }
                    }
                    Text(
                        buildAnnotatedString {
                            append("$racha")
                            withStyle(SpanStyle(color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)) { append(if (racha == 1) " día" else " días") }
                        },
                        style = display(26.sp),
                    )
                }
            }
            item { ChipTabs(GoalTab.entries, vm.selectedTab, { it.label }, { vm.selectedTab = it }) }
            item {
                SectionTitle(vm.selectedTab.label) {
                    Text("${list.size} ${if (list.size == 1) "meta" else "metas"}", style = T.muted)
                }
            }
            if (list.isEmpty()) {
                item {
                    EmptyCard(
                        Icons.Rounded.TrackChanges,
                        when (vm.selectedTab) {
                            GoalTab.ACTIVAS -> "Sin metas activas"
                            GoalTab.COMPLETADAS -> "Aún no completas metas"
                            GoalTab.PRIVADAS -> "Sin metas privadas"
                        },
                        "Convierte una intención en pasos concretos con una nueva meta.",
                    )
                }
            }
            items(list, key = { it.id }) { goal -> GoalCard(goal) { stepId -> vm.toggleStep(goal.id, stepId) } }
            item { Spacer(Modifier.height(170.dp)) }
        }
        FloatingAddButton("Nueva meta") { vm.createOpen = true }
        AnimatedVisibility(
            vm.confettiVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
        ) {
            Row(
                Modifier.height(44.dp).clip(CircleShape).background(C.primaryContainer).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = C.onPrimaryContainer, modifier = Modifier.size(18.dp))
                Text("¡Paso completado! +5 pts", color = C.onPrimaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GoalCard(goal: Goal, onToggleStep: (String) -> Unit) {
    val context = LocalContext.current
    val color = goal.axis.tint
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconCircle(goal.axis.icon, color)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(goal.name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${goal.axis.label} · Límite ${deadlineLabel(goal.deadline)}", style = T.muted)
            }
            IconTap(Icons.Rounded.IosShare, "Compartir meta", {
                if (goal.visibility == GoalVisibility.PRIVADA) Alerts.show("Meta privada", "Solo tú puedes ver esta meta.")
                else shareText(context, "Mi meta en Locked In: ${goal.name} (${goal.progress}% completada).")
            }, tint = C.muted, size = 20.dp)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${goal.progress}%", style = display(30.sp), color = color, modifier = Modifier.weight(1f))
            Text("${goal.doneSteps}/${goal.steps.size} pasos", color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        ProgressBar(goal.progress, color)
        Column {
            Divider()
            goal.steps.forEach { step ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).tap { onToggleStep(step.id) }.semantics { selected = step.done },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CheckCircle(step.done, 22.dp)
                    Text(
                        step.label, color = if (step.done) C.faint else C.text, fontSize = 14.sp,
                        textDecoration = if (step.done) TextDecoration.LineThrough else TextDecoration.None,
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalForm(vm: GoalsViewModel) {
    FormSheet(vm.createOpen, onDismiss = vm::closeForm, eyebrow = "Diseña tu siguiente paso", title = "Nueva meta") {
        FieldBox("Nombre de la meta", vm.name, { vm.name = it }, "Ej. Correr mi primer 10K", limit = 52)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Eje")
            AxisPicker(vm.axis) { vm.axis = it }
        }
        FieldBox("Fecha límite · DD/MM/AAAA", vm.deadline, { vm.deadline = it }, "28/10/2026", limit = 10, keyboardType = KeyboardType.Number)
        FieldBox(
            "Pasos intermedios · uno por línea", vm.stepsInput, { vm.stepsInput = it },
            "Definir el plan semanal\nCompletar el primer hito\nAlcanzar la meta", multiline = true, minHeight = 96.dp, limit = 300,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Visibilidad")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GoalVisibility.entries.forEach { v ->
                    Chip(
                        v.label, vm.visibility == v, { vm.visibility = v }, Modifier.weight(1f),
                        icon = if (v == GoalVisibility.PUBLICA) Icons.Rounded.Public else Icons.Rounded.Lock,
                    )
                }
            }
        }
        PillButton("Crear meta", vm::create, height = 50.dp)
    }
}

// MARK: Retos

@Composable
private fun ChallengesTab(vm: ChallengesViewModel) {
    val mine = vm.mine
    val mineIds = vm.myChallenges.map { it.id }.toSet()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            item { HeaderRow("Constancia en comunidad", "Retos", "Crear") { vm.createOpen = true } }
            if (!vm.loadedMine) {
                item { Loading() }
            } else if (mine.isNotEmpty()) {
                item {
                    SectionTitle(
                        "Mis retos activos",
                        if (vm.pendingToday == 0) "Todo cumplido hoy" else "${vm.pendingToday} pendiente${if (vm.pendingToday == 1) "" else "s"} hoy",
                    )
                }
                items(mine, key = { it.id }) { c ->
                    MyChallengeCard(c, busy = vm.checkIns.busyId == c.id) { vm.checkIns.checkIn(c) }
                }
            }
            if (vm.showPopular(RetosMode.ACTIVE)) {
                item { SectionTitle("Retos populares", "Únete y compite en el ranking") }
                items(vm.popular, key = { "popular-${it.id}" }) { c ->
                    PopularChallengeCard(c, c.id in mineIds, vm.joiningId == c.id) { vm.join(c) }
                }
            }
            item { Spacer(Modifier.height(170.dp)) }
        }
        FloatingAddButton("Nuevo reto") { vm.createOpen = true }
    }
}

/** Botón de check-in compartido por la tarjeta y el detalle. */
@Composable
fun CheckInButton(challenge: MyChallenge, busy: Boolean, onPress: () -> Unit) {
    when {
        challenge.finished -> StatusPill(Icons.Rounded.EmojiEvents, "Reto completado", C.accentDeep)
        challenge.doneToday -> StatusPill(Icons.Rounded.Check, "Día ${challenge.checkIns} cumplido · vuelve mañana", C.surface2)
        else -> PillButton("Cumplí hoy · día ${challenge.checkIns + 1}", onPress, height = 46.dp, loading = busy)
    }
}

@Composable
private fun StatusPill(icon: ImageVector, text: String, background: Color) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(CircleShape).background(background).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, contentDescription = null, tint = C.accentText, modifier = Modifier.size(18.dp))
        Text(text, color = C.accentText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MyChallengeCard(c: MyChallenge, busy: Boolean, onCheckIn: () -> Unit) {
    val nav = LocalNav.current
    val color = c.axis.tint
    val pct = minOf(100, (c.checkIns.toDouble() / maxOf(c.durationDays, 1) * 100).toInt())
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(R.tile)).tap(enabled = c.shared) { nav.reto(c.id) },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AxisTag(c.axis)
                Spacer(Modifier.weight(1f))
                Text(c.hashtag, color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(c.name, color = C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (c.info.description.isNotEmpty()) Text(c.info.description, color = C.muted, fontSize = 14.sp, lineHeight = 20.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Eyebrow("Día ${c.checkIns} de ${c.durationDays}", C.muted, Modifier.weight(1f))
                Text("$pct%", style = display(24.sp), color = color)
            }
            ProgressBar(pct, color)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (c.finished) "Terminado" else "${c.durationDays - c.checkIns} días para terminar", style = T.muted, modifier = Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = C.flame, modifier = Modifier.size(15.dp))
                    Text("${c.racha} seguidos", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (c.shared) Text("Ranking", color = C.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        CheckInButton(c, busy, onCheckIn)
    }
}

@Composable
private fun ChallengeForm(vm: ChallengesViewModel, onCreatedPublic: (String) -> Unit) {
    FormSheet(vm.createOpen, onDismiss = { vm.createOpen = false }, eyebrow = "Diseña tu siguiente meta", title = "Crear reto") {
        FieldBox("Nombre del reto", vm.name, { vm.name = it }, "Ej. Corre cada mañana", limit = 42)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Elige un eje")
            AxisPicker(vm.axis) { vm.axis = it }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Duración")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 14, 30, 60, 90).forEach { d -> Chip("${d}d", vm.duration == d, { vm.duration = d }, Modifier.weight(1f)) }
            }
        }
        FieldBox("Descripción", vm.description, { vm.description = it }, "¿Qué vas a lograr y cómo?", multiline = true, minHeight = 80.dp, limit = 180)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel("Visibilidad")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChallengeVisibility.entries.forEach { v ->
                    Chip(
                        v.label, vm.privacy == v, { vm.privacy = v }, Modifier.weight(1f),
                        icon = if (v == ChallengeVisibility.PUBLICO) Icons.Rounded.Public else Icons.Rounded.Lock,
                    )
                }
            }
            Text(
                if (vm.privacy == ChallengeVisibility.PUBLICO) "Cualquiera puede unirse y verás un ranking con su avance. Después podrás invitar a tus amigos."
                else "Solo tú lo verás. Ideal para hábitos personales.",
                style = T.muted,
            )
        }
        PillButton("Crear reto", { vm.create(onCreatedPublic) }, height = 50.dp, loading = vm.creating)
    }
}

// MARK: 6 Ejes

@Composable
private fun AxesTab(vm: AxesViewModel) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val profile = state.profile
    val average = Axis.entries.sumOf { profile?.pct(it) ?: 0 } / Axis.entries.size
    val purpose = profile?.proposito?.trim().orEmpty()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle("Equilibrio hoy", "Mis 6 Ejes", Modifier.weight(1f))
                Column(
                    Modifier.size(68.dp).border(2.dp, C.accent, CircleShape),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text("$average%", style = display(22.sp))
                    Text("Prom.", color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().card().tap { nav.profileTab() }.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = C.accentText, modifier = Modifier.size(30.dp))
                Eyebrow("Mi propósito · El centro")
                Text(purpose.ifEmpty { DEFAULT_PURPOSE }, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
        }
        items(Axis.entries) { axis ->
            val pct = profile?.pct(axis) ?: 0
            val total = profile?.habits(axis)?.size ?: 0
            val done = profile?.doneToday(axis)?.size ?: 0
            Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconCircle(axis.icon, axis.tint, size = 48.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(axis.label, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(axis.sub, style = T.muted)
                    }
                    Text("$pct%", style = display(30.sp), color = axis.tint)
                }
                ProgressBar(pct, axis.tint)
                Text(
                    if (total == 0) axis.desc else "$done de $total hábitos cumplidos hoy",
                    color = if (total == 0) C.muted else C.text, fontSize = 14.sp, lineHeight = 20.sp,
                )
                PillButton(
                    if (total == 0) "Crear mis hábitos" else "Registrar avance",
                    { vm.open(axis) }, kind = PillKind.SECONDARY, height = 44.dp,
                    icon = if (total == 0) Icons.Rounded.Add else Icons.Rounded.Checklist,
                )
            }
        }
        item { DockSpacer() }
    }
}

/** Checklist de hábitos del eje: se palomea cada día y de ahí sale el %. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AxisProgressSheet(vm: AxesViewModel) {
    val state by Session.state.collectAsStateWithLifecycle()
    val axis = vm.selectedAxis
    val habits = axis?.let { state.profile?.habits(it) }.orEmpty()
    val doneIds = axis?.let { state.profile?.doneToday(it) }.orEmpty()
    val pct = axis?.let { state.profile?.pct(it) } ?: 0
    FormSheet(axis != null, onDismiss = vm::close, eyebrow = "Hábitos de hoy · ${axis?.label.orEmpty()}", title = if (habits.isEmpty()) "Crea tus hábitos" else "¿Qué cumpliste hoy?") {
        if (axis == null) return@FormSheet
        if (habits.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProgressBar(pct, axis.tint, Modifier.weight(1f), 8.dp)
                Text("$pct%", style = display(22.sp), color = axis.tint)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                habits.forEach { habit ->
                    val done = habit.id in doneIds
                    Row(
                        Modifier.fillMaxWidth().card(R.tile, if (done) C.accentDeep else C.surface, if (done) C.accent else C.line)
                            .clickable(enabled = !vm.editing && vm.busy == null, role = Role.Checkbox) { vm.toggle(habit, !done) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .semantics(mergeDescendants = true) { stateDescription = if (done) "Cumplido" else "Pendiente" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (vm.busy == habit.id) CircularProgressIndicator(color = C.accentText, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        else CheckCircle(done)
                        Text(
                            habit.texto, color = if (done) C.accentText else C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            textDecoration = if (done) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f),
                        )
                        if (vm.editing) IconTap(Icons.Rounded.Close, "Quitar ${habit.texto}", { vm.remove(habit) }, tint = C.danger, size = 20.dp)
                    }
                }
            }
            Text(
                if (vm.editing) "Terminar de editar" else "Editar hábitos",
                color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tap { vm.editing = !vm.editing },
            )
        } else {
            Text("Escribe lo que quieres cumplir cada día en ${axis.label}. Tu % del eje es lo que palomees hoy y se reinicia cada día.", style = T.muted)
            FieldLabel("Ideas para empezar")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HABIT_IDEAS[axis].orEmpty().forEach { idea -> Chip(idea, false, { vm.add(idea) }, icon = Icons.Rounded.Add, enabled = vm.busy == null) }
            }
        }
        if (habits.size < MAX_HABITS && (habits.isEmpty() || vm.editing || habits.size < 3)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FieldBox("Nuevo hábito", vm.newHabit, { vm.newHabit = it }, "Ej. ${HABIT_IDEAS[axis]?.first().orEmpty()}", Modifier.weight(1f), limit = 60)
                PillButton("Agregar", { vm.add() }, height = 48.dp, full = false, enabled = vm.newHabit.isNotBlank(), loading = vm.busy == "nuevo")
            }
        }
        Text("Cada hábito cumplido suma 5 puntos y mantiene tu racha. Mañana empiezas de cero.", style = T.muted)
        PillButton("Listo", vm::close, kind = PillKind.SECONDARY, height = 46.dp)
    }
}

// MARK: - Detalle de reto

@Composable
fun RetoScreen(id: String, nuevo: Boolean) {
    val vm: ChallengeDetailViewModel = viewModel(key = "reto-$id") { ChallengeDetailViewModel(id) }
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val context = LocalContext.current
    val challenge = vm.challenge
    val goBack = { nav.back(com.lockedin.app.templates.Routes.AVANCES) }

    Column(Modifier.fillMaxSize()) {
        StackHeader(challenge?.info?.hashtag?.ifEmpty { null } ?: "Reto", onBack = goBack)
        when {
            vm.missing -> EmptyText("Este reto ya no existe.")
            challenge == null -> Loading()
            else -> {
                val info = challenge.info
                val ranking = vm.participants.filter { it.uid !in state.blocked }
                val myRank = ranking.indexOfFirst { it.uid == state.uid }.takeIf { it >= 0 }?.plus(1)
                val mine = vm.mine
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (nuevo) {
                        item {
                            Column(Modifier.fillMaxWidth().card(R.card, C.accentDeep, C.accent).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("¡Tu reto está listo!", color = C.accentText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("Los retos se cumplen mejor acompañado. Invita a alguien para que compitan en el ranking.", style = T.muted)
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            AxisTag(info.axis)
                            Text(info.name, style = display(26.sp))
                            if (info.description.isNotEmpty()) Text(info.description, color = C.muted, fontSize = 15.sp, lineHeight = 21.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Fact("${info.durationDays}", "días")
                                Fact("${challenge.participantCount}", if (challenge.participantCount == 1) "participante" else "participantes")
                                Fact("${vm.doneToday()}", "cumplieron hoy")
                            }
                            Text("Creado por ${challenge.creatorName}", color = C.faint, fontSize = 12.sp)
                        }
                    }
                    item {
                        if (mine != null) {
                            Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Eyebrow("Tu avance", modifier = Modifier.weight(1f))
                                    if (myRank != null) Text("#$myRank en el ranking", color = C.accentText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    buildAnnotatedString {
                                        append("Día ${mine.checkIns} ")
                                        withStyle(SpanStyle(color = C.muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)) { append("de ${mine.durationDays}") }
                                    },
                                    style = display(30.sp),
                                )
                                ProgressBar(minOf(100, mine.checkIns * 100 / maxOf(mine.durationDays, 1)))
                                CheckInButton(mine, busy = vm.checkIns.busyId == mine.id) { vm.checkIns.checkIn(mine) }
                                if (mine.checkIns > 0) {
                                    PillButton(
                                        "Compartir mi avance", { vm.checkIns.achievement = challengeAchievement(mine, mine.checkIns, state.actor?.name) },
                                        kind = PillKind.GHOST, height = 40.dp, icon = Icons.Rounded.IosShare, textColor = C.text,
                                    )
                                }
                            }
                        } else {
                            PillButton("Unirme al reto", vm::join, height = 50.dp, loading = vm.joining)
                        }
                    }
                    item {
                        PillButton(
                            "Retar a un amigo",
                            {
                                shareText(
                                    context,
                                    "Te reto: \"${info.name}\" ${info.hashtag} en Locked In. ${info.durationDays} días, un check-in al día. ¿Te animas? lockedin://reto/${challenge.id}",
                                )
                            },
                            kind = PillKind.OUTLINE, height = 46.dp, icon = Icons.AutoMirrored.Rounded.Send,
                        )
                    }
                    item { Text("Ranking", style = T.h2, modifier = Modifier.padding(top = 6.dp)) }
                    if (ranking.isEmpty()) item { EmptyText("Nadie ha empezado todavía. ¡Sé el primero!") }
                    itemsIndexed(ranking, key = { _, p -> p.uid }) { index, p -> RankRow(index, p, info.durationDays, me = p.uid == state.uid, friend = p.uid in state.following) }
                    if (mine != null) {
                        item {
                            Text(
                                "Salir del reto", color = C.danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().clip(CircleShape).tap { vm.leave(onLeft = goBack) }.padding(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    AchievementShareModal(vm.checkIns.achievement) { vm.checkIns.achievement = null }
}

@Composable
private fun RowScope.Fact(value: String, label: String) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(R.tile)).background(C.surface2).padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = display(22.sp))
        Text(label, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val medals = listOf(Color(0xFFE3B341), Color(0xFFC0C0C0), Color(0xFFC08457))

@Composable
private fun RankRow(index: Int, p: Participant, total: Int, me: Boolean, friend: Boolean) {
    val nav = LocalNav.current
    val tag = if (me) " · Tú" else if (friend) " · Sigues" else ""
    val sub = "Día ${p.checkIns}/$total" + (if (p.racha > 1) " · ${p.racha} seguidos" else "") + (if (p.lastCheckIn == dayKey()) " · hoy" else "")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(R.tile)).background(if (me) C.surface else Color.Transparent)
            .tap { nav.user(p.uid) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index < 3) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(medals[index]), contentAlignment = Alignment.Center) {
                Text("${index + 1}", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        } else {
            Text("${index + 1}", color = C.faint, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
        }
        Avatar(p.nombre, p.photoURL, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.nombre + tag, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = C.muted, fontSize = 12.sp)
        }
        ProgressBar(minOf(100, p.checkIns * 100 / maxOf(total, 1)), modifier = Modifier.width(56.dp), height = 4.dp)
    }
}
