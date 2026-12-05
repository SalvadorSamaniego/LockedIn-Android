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
    actions: @Composable RowScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxWidth()
            .drawBehind { drawRect(Brush.radialGradient(listOf(Color(0xFF161B0E), Color.Black), center = Offset(size.width / 2, 0f), radius = size.maxDimension * 0.7f)) }
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(contentAlignment = Alignment.BottomCenter) {
            AxisWheel(name, photoURL, percents)
            Row(
                Modifier.offset(y = 2.dp).height(26.dp).clip(CircleShape).background(Color.Black).border(1.dp, C.line, CircleShape).padding(horizontal = 10.dp),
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
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(R.card)).border(1.dp, C.line, RoundedCornerShape(R.card)).height(IntrinsicSize.Min)) {
            stats.forEachIndexed { index, (value, label) ->
                if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(C.line))
                Column(Modifier.weight(1f).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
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

private val activityShades = listOf(Color(0xFF1A1A1A), Color(0xFF2E3A1C), Color(0xFF4F5A2A), Color(0xFF7A8C40), Color(0xFFB4C66A))

/** Calendario del mes actual coloreado por cantidad de actividad. */
@Composable
private fun ActivityCalendar(counts: Map<Int, Int>) {
    val today = java.time.LocalDate.now()
    val first = today.withDayOfMonth(1)
    val days = today.lengthOfMonth()
    val offset = first.dayOfWeek.value - 1 // lunes primero
    val month = first.format(java.time.format.DateTimeFormatter.ofPattern("LLLL 'de' yyyy", ES_MX)).replaceFirstChar { it.uppercase() }
    Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Actividad", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(month, color = C.muted, fontSize = 12.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            "LMXJVSD".forEach { d -> Text("$d", color = C.faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        (0 until (offset + days + 6) / 7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                (0 until 7).forEach { col ->
                    val day = week * 7 + col - offset + 1
                    if (day < 1 || day > days) {
                        Spacer(Modifier.weight(1f).height(32.dp))
                    } else {
                        val count = counts[day] ?: 0
                        val shape = RoundedCornerShape(10.dp)
                        Box(
                            Modifier.weight(1f).height(32.dp).clip(shape).background(activityShades[minOf(count, 4)])
                                .border(1.5.dp, if (day == today.dayOfMonth) C.text else Color.Transparent, shape)
                                .semantics { contentDescription = "Día $day: $count actividades" },
                            contentAlignment = Alignment.Center,
                        ) { Text("$day", color = if (count >= 3) Color(0xFF0B0D09) else C.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            Text("Menos", color = C.faint, fontSize = 11.sp)
            activityShades.forEach { Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
            Text("Más", color = C.faint, fontSize = 11.sp)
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
    val listItems = when (vm.vista) {
        ProfileTab.Logros -> vm.myPosts
        ProfileTab.Retos -> vm.challenges
        ProfileTab.Metas -> vm.goals
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mi perfil", color = C.muted, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconTap(Icons.Rounded.NotificationsNone, "Notificaciones", { nav.notifications() })
            IconTap(Icons.Rounded.Settings, "Ajustes", { nav.ajustes() })
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                if (vm.editando) {
                    EditCard(vm)
                } else {
                    ProfileHero(
                        name = name, handle = handle, photoURL = profile?.photoURL.orEmpty(), points = points, streak = racha,
                        bio = profile?.bio?.trim().orEmpty(), purpose = purpose.ifEmpty { DEFAULT_PURPOSE }, purposeLabel = "Mi propósito · El centro",
                        percents = percents,
                        stats = listOf(formatCount(vm.myPosts.size) to "Logros", formatCount(vm.followers) to "Seguidores", formatCount(state.following.size) to "Siguiendo"),
                    ) {
                        PillButton("Editar perfil", vm::startEditing, Modifier.weight(1f), height = 44.dp)
                        PillButton(
                            "Compartir",
                            { shareText(context, "Sígueme en Locked In: $name — ${levelFor(points).name}, $racha días de racha.") },
                            kind = PillKind.SECONDARY, height = 44.dp, full = false, icon = Icons.Rounded.IosShare,
                        )
                    }
                }
            }
            item {
                Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LevelCard(points)
                    ActivityCalendar(vm.activityCounts)
                    AxisBars("Mis 6 ejes", percents)
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard(Icons.Rounded.LocalFireDepartment, C.flame, "$racha", "Días de racha · récord $rachaMax")
                        StatCard(Icons.Rounded.TrackChanges, C.accentText, "${vm.goalsDone}", "Metas cumplidas")
                        StatCard(Icons.Rounded.Bolt, Color(0xFF7F95C6), "${vm.challengesDone}", "Retos ganados")
                    }
                    Text("Insignias", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Badges(
                        listOf(
                            Triple(Icons.Rounded.MilitaryTech, "Primer logro", vm.myPosts.isNotEmpty()),
                            Triple(Icons.Rounded.LocalFireDepartment, "7 días", rachaMax >= 7),
                            Triple(Icons.Rounded.SportsMartialArts, "21 días", rachaMax >= 21),
                            Triple(Icons.Rounded.TrackChanges, "Primera meta", vm.goalsDone >= 1),
                            Triple(Icons.Rounded.EmojiEvents, "100 días", rachaMax >= 100),
                            Triple(Icons.Rounded.Bolt, "10 retos", vm.challengesDone >= 10),
                        ),
                    )
                }
            }
            item {
                Box(Modifier.padding(horizontal = 14.dp)) { ChipTabs(ProfileTab.entries, vm.vista, { it.name }, { vm.vista = it }) }
            }
            if (listItems.isEmpty()) {
                item {
                    EmptyText(
                        when (vm.vista) {
                            ProfileTab.Logros -> "Aún no publicas logros."
                            ProfileTab.Retos -> "Aún no tienes retos."
                            ProfileTab.Metas -> "Aún no tienes metas."
                        },
                    )
                }
            }
            items(listItems, key = { "${vm.vista}-${it.id}" }) { item ->
                ItemRow(item, vm.vista) {
                    when (vm.vista) {
                        ProfileTab.Logros -> nav.post(item.id)
                        ProfileTab.Retos -> nav.reto(item.id)
                        ProfileTab.Metas -> nav.metas()
                    }
                }
            }
            item { DockSpacer() }
        }
    }
}

@Composable
private fun EditCard(vm: ProfileViewModel) {
    Column(Modifier.padding(16.dp).fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("Mi perfil")
            Text("Editar perfil", style = display(24.sp))
        }
        FieldBox("Nombre", vm.nombre, { vm.nombre = it }, "Tu nombre", limit = 40)
        FieldBox("Bio", vm.bio, { vm.bio = it }, "Quién eres en una línea", multiline = true, minHeight = 80.dp, limit = 160)
        FieldBox("Mi propósito · El centro", vm.proposito, { vm.proposito = it }, DEFAULT_PURPOSE, multiline = true, minHeight = 80.dp, limit = 120)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cancelar", vm::cancelEditing, Modifier.weight(1f), kind = PillKind.SECONDARY, height = 46.dp, enabled = !vm.guardando)
            PillButton("Guardar", vm::save, Modifier.weight(1f), height = 46.dp, loading = vm.guardando, enabled = vm.nombre.isNotBlank())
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
private fun Badges(list: List<Triple<ImageVector, String, Boolean>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (icon, name, earned) ->
                    Column(
                        Modifier.weight(1f).card(R.card, C.surface, if (earned) C.accent else C.line).padding(vertical = 16.dp, horizontal = 8.dp)
                            .semantics(mergeDescendants = true) { stateDescription = if (earned) "Obtenida" else "Bloqueada" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(icon, contentDescription = null, tint = if (earned) C.accentText else C.muted, modifier = Modifier.size(28.dp).alpha(if (earned) 1f else 0.25f))
                        Text(name, color = if (earned) C.text else C.faint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
    LaunchedEffect(posts.map { it.id }) { vm.likes.refresh(posts) }

    Column(Modifier.fillMaxSize()) {
        StackHeader("", onBack = { nav.back() }) {
            if (profile != null) IconTap(Icons.Rounded.MoreHoriz, "Opciones del perfil", { moderation.openUserMenu(Target(uid, name)) })
        }
        when {
            vm.missing -> EmptyText("Este perfil todavía no está disponible. Aparecerá cuando esta persona vuelva a abrir la app.")
            profile == null -> Loading()
            isBlocked -> Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name, profile.photoURL, 80.dp)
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
                        ) {
                            PillButton(
                                if (isFollowing) "Siguiendo" else "Seguir", vm::follow, Modifier.weight(1f),
                                kind = if (isFollowing) PillKind.SECONDARY else PillKind.PRIMARY, height = 44.dp, loading = vm.busyFollow,
                            )
                        }
                    }
                    item { Box(Modifier.padding(horizontal = 14.dp)) { AxisBars("Sus 6 ejes", percents) } }
                    item { Text("Logros", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 6.dp)) }
                    if (posts.isEmpty()) item { EmptyText("Todavía no comparte logros.") }
                    items(posts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            liked = post.id in vm.likes.liked,
                            onLike = { vm.likes.toggle(post) },
                            isMine = false,
                            isFollowing = isFollowing,
                            onToggleFollow = { scope.toggleFollow(uid) },
                            linkAuthor = false,
                            onMore = { moderation.openPostMenu(post) },
                        )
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
                Column(Modifier.fillMaxWidth().card(R.card, C.surface, Color(0xFF4A2226)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
        Column(Modifier.fillMaxWidth().card().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
