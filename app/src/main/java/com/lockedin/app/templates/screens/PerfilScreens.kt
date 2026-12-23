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
import kotlinx.coroutines.launch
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

/** @usuario a partir del nombre (sin acentos, en minúsculas, con puntos). */
private fun handleFrom(name: String): String = normalizeSearch(name).split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(".").ifEmpty { "usuario" }

// MARK: - Piezas del perfil

/** Rueda de ejes, nombre, nivel, bio, propósito, estadísticas y acciones. */
@Composable
private fun ProfileHero(
    name: String,
    handle: String,
    photoURL: String,
    points: Int,
    streak: Int,
    bio: String,
    purpose: String,
    purposeLabel: String,
    percents: Map<Axis, Int>,
    stats: List<Pair<String, String>>,
    colorIndex: Int? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .drawBehind { drawRect(Brush.radialGradient(listOf(C.accentDeep, C.bg), center = Offset(size.width / 2, 0f), radius = size.maxDimension * 0.7f)) }
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            AxisWheel(name, photoURL, percents, colorIndex = colorIndex)
            Row(
                Modifier.offset(y = 2.dp).height(26.dp).clip(CircleShape).background(C.white).border(1.dp, C.line, CircleShape).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = C.flame, modifier = Modifier.size(14.dp))
                Text("$streak", color = C.text, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Axis.entries.forEach { a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(a.icon, contentDescription = null, tint = a.tint, modifier = Modifier.size(12.dp))
                    Text("${percents[a] ?: 0}%", color = C.muted, fontSize = 11.sp)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, style = display(26.sp), textAlign = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("@$handle", color = C.muted, fontSize = 14.sp)
                Box(
                    Modifier.height(24.dp).clip(CircleShape).background(C.accentDeep).border(1.dp, C.accent, CircleShape).padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(levelFor(points).name, color = C.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
            if (bio.isNotEmpty()) Text(bio, style = T.body, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 300.dp))
        }
        Column(Modifier.fillMaxWidth().card().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = C.accentText, modifier = Modifier.size(16.dp))
                Eyebrow(purposeLabel)
            }
            Text("“$purpose”", style = display(18.sp, FontWeight.SemiBold), textAlign = TextAlign.Center)
        }
        // Indicadores en píldoras bien redondeadas, cada una con su entrada escalonada.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stats.forEachIndexed { index, (value, label) ->
                Column(
                    Modifier.weight(1f).springIn(index + 2).clip(RoundedCornerShape(32.dp)).background(C.surface).padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(value, style = display(20.sp))
                    Text(label, color = C.muted, fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

@Composable
private fun AxisBars(title: String, percents: Map<Axis, Int>) {
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Axis.entries.forEach { a ->
            Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(a.icon, contentDescription = null, tint = a.tint, modifier = Modifier.size(18.dp))
                Text(a.label, color = C.text, fontSize = 13.sp, modifier = Modifier.width(86.dp))
                ProgressBar(percents[a] ?: 0, a.tint, Modifier.weight(1f), height = 5.dp)
                Text("${percents[a] ?: 0}%", color = C.muted, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
            }
        }
    }
}


// MARK: - Mi perfil

@Composable
fun PerfilScreen(vm: ProfileViewModel = viewModel()) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val profile = state.profile
    val user = state.user
    val name = profile?.nombre?.ifEmpty { null } ?: user?.displayName?.ifEmpty { null } ?: "Usuario"
    val handle = (user?.email ?: "usuario").substringBefore('@').lowercase()
    val points = profile?.puntos ?: 0
    val racha = effectiveStreak(profile)
    val rachaMax = maxOf(profile?.rachaMax ?: 0, racha)
    val percents = Axis.entries.associateWith { profile?.pct(it) ?: 0 }
    val purpose = profile?.proposito?.trim().orEmpty()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var shareOpen by remember { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(ProfileSection.PUBLICACIONES) }
    val listTab = if (vm.vista == ProfileTab.Logros) ProfileTab.Retos else vm.vista
    var assessOpen by remember { mutableStateOf(false) }
    var assessSaving by remember { mutableStateOf(false) }
    var badgeOpen by remember { mutableStateOf<Badge?>(null) }
    var celebrate by remember { mutableStateOf(false) }
    var gearTurns by remember { mutableStateOf(0) }
    val badgeStats = BadgeStats(
        rachaMax = rachaMax,
        posts = vm.myPosts.size,
        goalsDone = vm.goalsDone,
        challengesDone = vm.challengesDone,
        focusSessions = profile?.enfoque?.sesiones ?: 0,
        assessed = profile?.autoevaluacion != null,
    )
    val earned = Badge.entries.filter { it.earned(badgeStats) }.toSet()
    // Espera a que carguen logros, metas y retos antes de celebrar una insignia nueva.
    LaunchedEffect(earned, state.uid) {
        val uid = state.uid ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1500)
        BadgeCelebrations.newlyEarned(uid, earned).firstOrNull()?.let {
            celebrate = true
            badgeOpen = it
        }
    }
    val listItems = when (listTab) {
        ProfileTab.Logros -> vm.myPosts
        ProfileTab.Retos -> vm.challenges
        ProfileTab.Metas -> vm.goals
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Perfil", style = display(24.sp), modifier = Modifier.weight(1f))
            IconTap(Icons.Rounded.NotificationsNone, "Notificaciones", { nav.notifications() })
            // El engranaje da medio giro con resorte y abre Ajustes.
            Box(
                Modifier.size(44.dp).clip(CircleShape).springClick {
                    gearTurns += 1
                    scope.launch {
                        kotlinx.coroutines.delay(220)
                        nav.ajustes()
                    }
                }.semantics { contentDescription = "Ajustes" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = C.text, modifier = Modifier.size(24.dp).turnOnChange(gearTurns))
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                run {
                    ProfileHero(
                        name = name, handle = handle, photoURL = profile?.photoURL.orEmpty(), points = points, streak = racha,
                        bio = profile?.bio?.trim().orEmpty(), purpose = purpose.ifEmpty { DEFAULT_PURPOSE }, purposeLabel = "Mi propósito · El centro",
                        percents = percents,
                        stats = listOf(formatCount(vm.myPosts.size) to "Logros", formatCount(vm.followers) to "Seguidores", formatCount(state.following.size) to "Siguiendo"),
                        colorIndex = profile?.avatarColor,
                    ) {
                        PillButton("Editar perfil", vm::startEditing, Modifier.weight(1f), height = 50.dp)
                        PillButton(
                            "Compartir",
                            { shareOpen = true },
                            kind = PillKind.SECONDARY, height = 44.dp, full = false, icon = Icons.Rounded.IosShare,
                        )
                    }
                }
            }
            // Pestañas tipo Instagram: Publicaciones (cuadrícula) y Progreso (nivel, ejes, insignias…).
            item {
                UnderlineTabs(ProfileSection.entries, section, { it.label }, { section = it }, Modifier.padding(top = 4.dp, bottom = 2.dp))
            }
            if (section == ProfileSection.PUBLICACIONES) {
                postGridItems(vm.gridPosts, onOpen = { nav.post(it) }, onAdd = { nav.publicar() })
                if (vm.gridPosts.isEmpty()) item { EmptyText("Publica tu primer logro: una foto o un avance que quieras presumir.") }
            } else {
            item {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LevelCard(points)
                    AxisBars("Mis 6 ejes", percents)
                    AssessmentCard(profile?.autoevaluacion) { assessOpen = true }
                    Row(
                        Modifier.fillMaxWidth().card(R.tile).tap { nav.resumen() }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Insights, contentDescription = null, tint = C.accentText, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Resumen semanal", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("Tu semana pasada contra la anterior.", style = T.muted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.faint)
                    }
                    Row(
                        Modifier.fillMaxWidth().card(R.tile).tap { nav.enfoque() }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = C.navyText, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Sesiones de enfoque", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("${profile?.enfoque?.sesiones ?: 0} sesiones · ${profile?.enfoque?.minutos ?: 0} minutos", style = T.muted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.faint)
                    }
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard(Icons.Rounded.LocalFireDepartment, C.flame, "$racha", "Días de racha · récord $rachaMax")
                        StatCard(Icons.Rounded.TrackChanges, C.accentText, "${vm.goalsDone}", "Metas cumplidas")
                        StatCard(Icons.Rounded.Bolt, C.navyText, "${vm.challengesDone}", "Retos ganados")
                    }
                    Text("Insignias", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text("${earned.size} de ${Badge.entries.size} · toca una para ver cómo se gana", style = T.muted)
                    BadgesGrid(badgeStats) { celebrate = false; badgeOpen = it }
                }
            }
            item {
                Box(Modifier.padding(horizontal = 14.dp)) { ChipTabs(listOf(ProfileTab.Retos, ProfileTab.Metas), listTab, { it.name }, { vm.vista = it }) }
            }
            if (listItems.isEmpty()) {
                item {
                    EmptyText(
                        when (listTab) {
                            ProfileTab.Logros -> "Aún no publicas logros."
                            ProfileTab.Retos -> "Aún no tienes retos."
                            ProfileTab.Metas -> "Aún no tienes metas."
                        },
                    )
                }
            }
            items(listItems, key = { "$listTab-${it.id}" }) { item ->
                ItemRow(item, listTab) {
                    when (listTab) {
                        ProfileTab.Logros -> nav.post(item.id)
                        ProfileTab.Retos -> nav.reto(item.id)
                        ProfileTab.Metas -> nav.metas()
                    }
                }
            }
            }
            item { DockSpacer() }
        }
    }
    StreakShareDialog(shareOpen, name, racha, levelFor(points).name, percents) { shareOpen = false }
    SelfAssessmentSheet(assessOpen, profile?.autoevaluacion, assessSaving, { assessOpen = false }) { values ->
        val uid = state.uid ?: return@SelfAssessmentSheet
        assessSaving = true
        scope.launch {
            try {
                Users.saveSelfAssessment(uid, values, profile)
                assessOpen = false
            } catch (e: Exception) {
                Alerts.show("No se pudo guardar", e.message ?: "Inténtalo de nuevo.")
            } finally {
                assessSaving = false
            }
        }
    }
    BadgeDetailSheet(badgeOpen, badgeStats, celebrate) { badgeOpen = null; celebrate = false }
    EditProfileSheet(vm, profile?.photoURL.orEmpty())
}

/**
 * Editar perfil en una hoja inferior: vista previa del avatar, 5 colores, nombre, bio y propósito.
 * Guardar escribe en Appwrite (users) y la copia pública se actualiza sola.
 */
@Composable
private fun EditProfileSheet(vm: ProfileViewModel, photoURL: String) {
    FormSheet(vm.editando, vm::cancelEditing, eyebrow = "Mi perfil", title = "Editar perfil") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.popOnChange(vm.avatarColor, 1.12f)) {
                Avatar(vm.nombre.ifBlank { "?" }, photoURL, 88.dp, colorIndex = vm.avatarColor)
            }
            if (photoURL.isNotBlank()) Text("Tu foto se muestra encima del color.", style = T.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics { contentDescription = "Color del avatar" }) {
                AVATAR_COLORS.forEachIndexed { i, color ->
                    val index = i + 1
                    val on = vm.avatarColor == index
                    Box(
                        Modifier.size(42.dp).popOnChange(on, 1.25f, enabled = on)
                            .border(if (on) 2.5.dp else 0.dp, if (on) color else Color.Transparent, CircleShape)
                            .padding(if (on) 4.dp else 0.dp)
                            .clip(CircleShape).background(color)
                            .springClick { vm.avatarColor = index }
                            .semantics { contentDescription = "Color ${i + 1}"; selected = on },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = C.white, modifier = Modifier.size(18.dp).turnOnChange(on, 360f))
                    }
                }
            }
        }
        FieldBox("Nombre", vm.nombre, { vm.nombre = it }, "Tu nombre", limit = 40)
        FieldBox("Bio", vm.bio, { vm.bio = it }, "Quién eres en una línea", multiline = true, minHeight = 80.dp, limit = 160)
        FieldBox("Mi propósito · El centro", vm.proposito, { vm.proposito = it }, DEFAULT_PURPOSE, multiline = true, minHeight = 80.dp, limit = 120)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cancelar", vm::cancelEditing, Modifier.weight(1f), kind = PillKind.SECONDARY, height = 50.dp, enabled = !vm.guardando)
            PillButton("Guardar", vm::save, Modifier.weight(1f), height = 50.dp, loading = vm.guardando, enabled = vm.nombre.isNotBlank())
        }
    }
}

@Composable
private fun LevelCard(points: Int) {
    val current = levelFor(points)
    val next = LEVELS.firstOrNull { it.points > points }
    val pct = if (next != null) (points * 100 / maxOf(next.points, 1)) else 100
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow("Nivel actual", C.muted)
                Text(current.name, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                buildAnnotatedString {
                    append("${formatCount(points)} ")
                    withStyle(SpanStyle(color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.Normal)) { append("PTS") }
                },
                style = display(22.sp),
            )
        }
        Row {
            Text("Experiencia", color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(next?.let { "${formatCount(points)} / ${formatCount(it.points)} pts · ${it.name}" } ?: "Nivel máximo", color = C.muted, fontSize = 12.sp)
        }
        ProgressBar(pct)
    }
}

@Composable
private fun RowScope.StatCard(icon: ImageVector, tint: Color, value: String, label: String) {
    Column(
        Modifier.weight(1f).fillMaxHeight().card().padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(value, style = display(24.sp))
        Text(label.uppercase(), color = C.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
    }
}

@Composable
private fun ItemRow(item: ProfileListItem, tab: ProfileTab, onClick: () -> Unit) {
    val axis = Axis.orNull(item.eje)
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 4.dp).fillMaxWidth().card().tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconCircle(axis?.icon ?: Icons.Rounded.Bolt, axis?.tint ?: C.flame)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Eyebrow(item.eje, C.muted)
            Text(item.txt, color = C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tab == ProfileTab.Logros) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.FavoriteBorder, contentDescription = null, tint = C.muted, modifier = Modifier.size(14.dp))
                Text(item.meta, color = C.muted, fontSize = 13.sp)
            }
        } else {
            Text(item.meta, color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// MARK: - Perfil público

@Composable
fun UserProfileScreen(uid: String) {
    val vm: UserProfileViewModel = viewModel(key = "user-$uid") { UserProfileViewModel(uid) }
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val moderation = rememberModeration()
    val scope = rememberCoroutineScope()

    // Mi propio perfil vive en la pestaña Perfil.
    if (uid == state.uid) {
        LaunchedEffect(Unit) { nav.profileTab() }
        return
    }

    val profile = vm.profile
    val name = profile?.nombre?.ifEmpty { null } ?: "Usuario"
    val isBlocked = uid in state.blocked
    val isFollowing = uid in state.following
    val posts = vm.posts(isFollowing)
    var section by rememberSaveable { mutableStateOf(ProfileSection.PUBLICACIONES) }

    Column(Modifier.fillMaxSize()) {
        StackHeader("", onBack = { nav.back() }) {
            if (profile != null) IconTap(Icons.Rounded.MoreHoriz, "Opciones del perfil", { moderation.openUserMenu(Target(uid, name)) })
        }
        when {
            vm.missing -> EmptyText("Este perfil todavía no está disponible. Aparecerá cuando esta persona vuelva a abrir la app.")
            profile == null -> Loading()
            isBlocked -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name, profile.photoURL, 80.dp, colorIndex = profile.avatarColor)
                Text(name, style = display(22.sp))
                Text("Bloqueaste a esta persona. No verás su contenido.", style = T.muted, textAlign = TextAlign.Center)
                PillButton("Desbloquear", { moderation.unblock(Target(uid, name)) }, kind = PillKind.SECONDARY, height = 44.dp, full = false)
            }
            else -> {
                val percents = Axis.entries.associateWith { profile.pct(it) }
                val purpose = profile.proposito.trim()
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        ProfileHero(
                            name = name, handle = handleFrom(name), photoURL = profile.photoURL, points = profile.puntos, streak = effectiveStreak(profile),
                            bio = profile.bio.trim(), purpose = purpose.ifEmpty { DEFAULT_PURPOSE }, purposeLabel = "Su propósito", percents = percents,
                            stats = listOf(formatCount(posts.size) to "Logros", formatCount(vm.followers) to "Seguidores", formatCount(profile.puntos) to "Puntos"),
                            colorIndex = profile.avatarColor,
                        ) {
                            PillButton(
                                if (isFollowing) "Siguiendo" else "Seguir", vm::follow, Modifier.weight(1f),
                                kind = if (isFollowing) PillKind.SECONDARY else PillKind.PRIMARY, height = 44.dp, loading = vm.busyFollow,
                            )
                        }
                    }
                    item { UnderlineTabs(ProfileSection.entries, section, { it.label }, { section = it }) }
                    if (section == ProfileSection.PUBLICACIONES) {
                        if (posts.isEmpty()) item { EmptyText("Todavía no comparte logros.") }
                        postGridItems(posts, onOpen = { nav.post(it) })
                    } else {
                        item { Box(Modifier.padding(horizontal = 14.dp)) { AxisBars("Sus 6 ejes de hoy", percents) } }
                        item {
                            Row(Modifier.padding(horizontal = 14.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatCard(Icons.Rounded.LocalFireDepartment, C.flame, "${effectiveStreak(profile)}", "Días de racha · récord ${profile.rachaMax}")
                                StatCard(Icons.Rounded.EmojiEvents, C.accentText, levelFor(profile.puntos).name, "Nivel")
                            }
                        }
                    }
                }
            }
        }
    }
    ModerationSheet(moderation)
}

// MARK: - Ajustes

private val HOURS = listOf(7, 8, 9, 12, 18, 20, 21, 22)
private fun formatHour(hora: Int) = "${if (hora % 12 == 0) 12 else hora % 12}:00 ${if (hora < 12) "a. m." else "p. m."}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AjustesScreen(vm: SettingsViewModel = viewModel()) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val context = LocalContext.current
    val reminder = state.profile?.recordatorio ?: com.lockedin.app.reminders.DEFAULT_REMINDER
    val comodin = comodinDisponible(state.profile)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), vm::onPermissionResult)
    val morningPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.onMorningPermissionResult(context, granted)
    }
    val morning = vm.morning
    val saveMorning = { next: com.lockedin.app.reminders.MorningSettings ->
        if (vm.morningNeedsPermission(context, next)) {
            vm.pendingMorning = next
            morningPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.saveMorning(context, next)
        }
    }
    val save = { next: ReminderSettings ->
        if (vm.needsPermission(context, next)) {
            vm.pendingReminder = next
            permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.save(next)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        StackHeader("Ajustes", onBack = { nav.back(com.lockedin.app.templates.Routes.PERFIL) })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            SettingsGroup("Frase de la mañana") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Recibir la frase del día", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Te llega al celular a la hora en que despiertas.", style = T.muted)
                    }
                    LiSwitch(morning.activo, { activo -> saveMorning(morning.copy(activo = activo)) })
                }
                if (morning.activo) {
                    Divider()
                    Text("¿A qué hora despiertas?", color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WelcomeViewModel.WAKE_TIMES.forEach { (h, m) ->
                            Chip(
                                "${if (h % 12 == 0) 12 else h % 12}:${"%02d".format(m)} ${if (h < 12) "a. m." else "p. m."}",
                                morning.hora == h && morning.minuto == m,
                                { saveMorning(morning.copy(hora = h, minuto = m)) },
                            )
                        }
                    }
                }
            }

            SettingsGroup("Recordatorio diario") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Avisarme para no romper mi racha", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Un aviso al día con tu racha y tus retos pendientes.", style = T.muted)
                    }
                    LiSwitch(reminder.activo, { activo -> save(reminder.copy(activo = activo)) }, enabled = !vm.saving)
                }
                if (reminder.activo) {
                    Divider()
                    Text("¿A qué hora?", color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HOURS.forEach { hora ->
                            Chip(
                                formatHour(hora), reminder.hora == hora && reminder.minuto == 0,
                                { save(ReminderSettings(activo = true, hora = hora, minuto = 0)) }, enabled = !vm.saving,
                            )
                        }
                    }
                }
            }

            SettingsGroup("Racha") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(if (comodin) Icons.Rounded.Shield else Icons.Rounded.RemoveModerator, contentDescription = null, tint = if (comodin) C.accentText else C.muted, modifier = Modifier.size(22.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (comodin) "Comodín semanal disponible" else "Comodín usado esta semana", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Si un día no registras nada, el comodín salva tu racha automáticamente cuando vuelves al día siguiente. Tienes uno por semana (se renueva el lunes).",
                            style = T.muted,
                        )
                    }
                }
                Divider()
                val pausa = state.profile?.pausa
                val paused = rachaEnPausa(state.profile)
                val upcoming = pausa != null && !paused && pausa.desde > dayKey()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.AcUnit, contentDescription = null, tint = if (paused || upcoming) C.navyText else C.muted, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                paused -> "Racha congelada"
                                upcoming -> "Pausa programada"
                                else -> "Congelar racha"
                            },
                            color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            when {
                                (paused || upcoming) && pausa != null -> "Vuelves a contar el ${pauseEndLabel(pausa)}."
                                state.profile?.puedePausar == true -> "¿Viaje o enfermedad? Pausa hasta $MAX_PAUSE_DAYS días sin perder tu racha. Una vez al mes."
                                else -> "Ya usaste tu pausa de este mes."
                            },
                            style = T.muted,
                        )
                    }
                    PillButton(if (paused || upcoming) "Ver" else "Pausar", { vm.pauseOpen = true }, kind = PillKind.SECONDARY, height = 34.dp, full = false)
                }
            }

            SettingsGroup("Usuarios bloqueados") {
                if (vm.blockedList.isEmpty()) Text("No has bloqueado a nadie.", color = C.muted, fontSize = 14.sp)
                vm.blockedList.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(item.nombre, null, 36.dp)
                        Text(item.nombre, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        PillButton("Desbloquear", { vm.unblock(item.uid) }, kind = PillKind.SECONDARY, height = 34.dp, full = false)
                    }
                }
            }

            SettingsGroup("Cuenta") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Sesión iniciada como", style = T.muted)
                    Text(state.user?.email.orEmpty(), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            PillButton("Cerrar sesión", vm::logout, kind = PillKind.SECONDARY, icon = Icons.AutoMirrored.Rounded.Logout)

            if (vm.deleteOpen) {
                Column(Modifier.fillMaxWidth().card(R.card, C.surface, C.danger.copy(alpha = 0.35f)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = C.danger, modifier = Modifier.size(20.dp))
                        Text("Eliminar cuenta", color = C.danger, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Se borran tu perfil, logros y fotos, retos, metas, seguidores y notificaciones. Los comentarios que dejaste en logros de otras personas pueden seguir visibles. Esto no se puede deshacer.",
                        style = T.muted,
                    )
                    FieldBox("Escribe tu contraseña para confirmar", vm.password, { vm.password = it }, "Contraseña", password = true)
                    if (vm.deleteError.isNotEmpty()) Text(vm.deleteError, color = C.danger, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    PillButton(
                        "Eliminar mi cuenta para siempre", vm::deleteAccount, kind = PillKind.DANGER, height = 46.dp,
                        enabled = vm.password.isNotEmpty() && !vm.deleting, loading = vm.deleting,
                    )
                    PillButton("Cancelar", vm::closeDelete, kind = PillKind.GHOST, height = 40.dp, enabled = !vm.deleting)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(CircleShape).tap { vm.deleteOpen = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = C.danger, modifier = Modifier.size(20.dp))
                    Text("Eliminar cuenta", color = C.danger, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    PauseStreakSheet(
        visible = vm.pauseOpen,
        racha = effectiveStreak(state.profile),
        pausa = state.profile?.pausa,
        paused = rachaEnPausa(state.profile),
        canPause = state.profile?.puedePausar == true,
        saving = vm.pauseSaving,
        onDismiss = { vm.pauseOpen = false },
        onPause = vm::pauseStreak,
        onResume = vm::resumeStreak,
    )
}


@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
        Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
