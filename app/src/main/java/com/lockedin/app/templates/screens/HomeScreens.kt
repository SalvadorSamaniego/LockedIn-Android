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

// MARK: - Inicio

@Composable
fun HomeScreen(vm: HomeViewModel = viewModel(), insights: InsightsViewModel = viewModel()) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val moderation = rememberModeration()
    val scope = rememberCoroutineScope()
    val profile = state.profile
    val axis = vm.dailyAxis()
    val daily = DAILY.getValue(axis)
    val done = profile?.retoDelDia == dayKey()
    val quote = remember(dayKey()) { DailyQuotes.forDate() }
    val savedIds by QuoteFavorites.ids.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf<DailyQuote?>(null) }
    var savedOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.uid) { state.uid?.let(QuoteFavorites::load) }
    val purpose = profile?.proposito?.trim().orEmpty()
    val posts = vm.visiblePosts(state.uid, state.following, state.blocked)
    val racha = effectiveStreak(profile)
    val paused = rachaEnPausa(profile)
    var streakOpen by remember { mutableStateOf(false) }
    val forgotten = insights.forgotten()
    val focus by com.lockedin.app.reminders.FocusTimer.session.collectAsStateWithLifecycle()
    var clock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(focus) {
        while (focus != null && focus?.paused == false) {
            clock = System.currentTimeMillis()
            kotlinx.coroutines.delay(1000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(54.dp).padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // Como en el diseño: sin logo ni título en Inicio; solo racha y notificaciones a la derecha.
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.height(34.dp).clip(CircleShape).background(Color(0xFFFFDCC4)).springClick { streakOpen = true }.padding(horizontal = 10.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "Racha de $racha días" + if (paused) ", en pausa" else "" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(if (paused) Icons.Rounded.AcUnit else Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = if (paused) C.navyText else C.flame, modifier = Modifier.size(16.dp))
                Text("$racha", color = C.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Box {
                IconTap(Icons.Rounded.FavoriteBorder, "Notificaciones", { nav.notifications() })
                if (state.unreadNotifications > 0) {
                    Box(Modifier.align(Alignment.TopEnd).offset(x = (-9).dp, y = 9.dp).size(11.dp).clip(CircleShape).background(C.bg).padding(2.dp).clip(CircleShape).background(C.like))
                }
            }
            IconTap(Icons.AutoMirrored.Rounded.Send, "Mensajes", { Alerts.show("Mensajes", "La bandeja de mensajes estará disponible próximamente.") }, size = 22.dp)
        }

        UnderlineTabs(FeedMode.entries, vm.feedMode, { it.label }, { vm.feedMode = it })

        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.feedMode == FeedMode.INICIO) {
                item {
                    QuoteCard(
                        quote = quote,
                        saved = quote.id in savedIds,
                        savedCount = savedIds.size,
                        onSave = { state.uid?.let { uid -> QuoteFavorites.toggle(uid, quote.id) } },
                        onShare = { sharing = quote },
                        onOpenSaved = { savedOpen = true },
                    )
                }
                item {
                    Row(
                        Modifier.padding(horizontal = 14.dp).fillMaxWidth()
                            .card(R.card, if (done) C.accentDeep else C.surface, if (done) C.accent else C.line).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconCircle(axis.icon, axis.tint)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Eyebrow("Reto del día · ${axis.label}")
                            Text(daily.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(if (done) "Cumplido. +5 puntos y tu racha sigue viva." else daily.detail, style = T.muted)
                        }
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).background(if (done) C.accentDeep else C.accent)
                                .clickable(enabled = !done && !vm.savingDaily, role = Role.Button, onClick = vm::completeDaily)
                                .semantics { contentDescription = "Cumplir reto del día" },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (vm.savingDaily) CircularProgressIndicator(color = C.white, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            else Icon(if (done) Icons.Rounded.Check else Icons.Rounded.Add, contentDescription = null, tint = if (done) C.accent else C.white)
                        }
                    }
                }
                if (forgotten != null) {
                    item {
                        ForgottenAxisCard(
                            forgotten = forgotten,
                            creating = insights.creatingChallenge,
                            onStart = { insights.startForgottenChallenge(forgotten) { nav.retos() } },
                            onDismiss = insights::dismissForgotten,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
                if (insights.summaryPending()) {
                    item { WeeklySummaryTeaser(insights.lastWeek(), { nav.resumen() }, Modifier.padding(horizontal = 14.dp)) }
                }
                item {
                    FocusTeaser(focus?.let { formatClock(it.remaining(clock)) }, { nav.enfoque() }, Modifier.padding(horizontal = 14.dp))
                }
                item {
                    Column(Modifier.padding(horizontal = 14.dp).padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        SectionTitle("Mis 6 ejes") {
                            Text("Ver todos", color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.tap { nav.ejes() })
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Axis.entries.forEach { a ->
                                Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    AxisRing(a, profile?.pct(a) ?: 0, 66.dp)
                                    Text(a.label, color = C.text, fontSize = 12.sp)
                                    Text("${profile?.pct(a) ?: 0}%", color = C.muted, fontSize = 11.sp)
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().card(R.tile).tap { nav.profileTab() }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.TrackChanges, contentDescription = null, tint = C.accentText, modifier = Modifier.size(24.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Eyebrow("Centro · Mi propósito")
                                Text(
                                    purpose.ifEmpty { "Define tu propósito — toca para escribirlo." },
                                    color = if (purpose.isEmpty()) C.muted else C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    fontStyle = if (purpose.isEmpty()) FontStyle.Italic else FontStyle.Normal,
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.faint)
                        }
                    }
                }
            }
            item {
                Text(
                    when (vm.feedMode) {
                        FeedMode.SIGUIENDO -> "De quienes sigues"
                        FeedMode.DESCUBRIR -> "Descubre gente nueva"
                        FeedMode.INICIO -> "Comunidad"
                    },
                    color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp).padding(top = 12.dp),
                )
            }
            when {
                vm.loadingFeed -> item { Loading() }
                vm.feedError.isNotEmpty() -> item { EmptyText(vm.feedError) }
                posts.isEmpty() -> item { FeedEmpty(vm.feedMode) { nav.publicar() } }
                else -> items(posts, key = { it.id }) { post ->
                    PostCard(
                        post = post,
                        liked = post.id in vm.likes.liked,
                        onLike = { vm.likes.toggle(post) },
                        isMine = post.authorUid == state.uid,
                        isFollowing = post.authorUid in state.following,
                        onToggleFollow = { scope.toggleFollow(post.authorUid) },
                        onMore = { moderation.openPostMenu(post) },
                    )
                }
            }
            item { DockSpacer() }
        }
    }
    ModerationSheet(moderation)
    StreakShareDialog(
        visible = streakOpen,
        name = profile?.nombre?.ifBlank { null } ?: state.actor?.name ?: "Yo",
        racha = racha,
        level = levelFor(profile?.puntos ?: 0).name,
        percents = Axis.entries.associateWith { profile?.pct(it) ?: 0 },
        onClose = { streakOpen = false },
    )
    SavedQuotesSheet(savedOpen, savedIds, onClose = { savedOpen = false }, onShare = { savedOpen = false; sharing = it }) { id ->
        state.uid?.let { uid -> QuoteFavorites.toggle(uid, id) }
    }
    QuoteShareModal(sharing) { sharing = null }
}

/**
 * Frase del día: la misma todo el día; cambia al día siguiente. Tarjeta editorial con el color
 * del eje que toca hoy, comilla grande de fondo y la semana de ejes abajo.
 */
@Composable
private fun QuoteCard(quote: DailyQuote, saved: Boolean, savedCount: Int, onSave: () -> Unit, onShare: () -> Unit, onOpenSaved: () -> Unit) {
    val category = quote.category
    val tint = category.tint
    val today = java.time.LocalDate.now()
    val weekday = today.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, ES_MX).replaceFirstChar { it.uppercase() }
    val shape = RoundedCornerShape(R.post)
    Box(
        Modifier.padding(horizontal = 14.dp).padding(top = 14.dp).fillMaxWidth().clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.22f), C.surface, C.surface)))
            .border(1.dp, tint.copy(alpha = 0.35f), shape),
    ) {
        Text(
            "“", style = display(120.sp), color = tint.copy(alpha = 0.18f),
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).offset(y = (-26).dp),
        )
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.clip(CircleShape).background(tint.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                    Text(category.label.uppercase(), color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                }
                Text("Frase de hoy · $weekday", color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(quote.text, style = display(23.sp, FontWeight.SemiBold), color = C.text, lineHeight = 30.sp)
            if (quote.author.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(18.dp).height(2.dp).background(tint))
                    Text(quote.author, color = tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // La semana de ejes: cada día toca uno; el de hoy resaltado.
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    QuoteCategory.entries.forEachIndexed { index, c ->
                        val isToday = index == today.dayOfWeek.value - 1
                        Box(Modifier.size(if (isToday) 10.dp else 6.dp).clip(CircleShape).background(if (isToday) c.tint else c.tint.copy(alpha = 0.35f)))
                    }
                    if (savedCount > 0) {
                        Text(
                            "Guardadas ($savedCount)", color = C.accentText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 6.dp).clip(CircleShape).tap(onClick = onOpenSaved).padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                }
                QuoteAction(if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, if (saved) "Quitar de guardadas" else "Guardar", if (saved) tint else C.text, onSave)
                Spacer(Modifier.width(8.dp))
                QuoteAction(Icons.Rounded.IosShare, "Compartir", C.text, onShare)
            }
        }
    }
}

@Composable
private fun QuoteAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(C.surface2).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
}

/** Frases que la persona guardó, de la más reciente a la más antigua. */
@Composable
private fun SavedQuotesSheet(visible: Boolean, ids: List<String>, onClose: () -> Unit, onShare: (DailyQuote) -> Unit, onRemove: (String) -> Unit) {
    FormSheet(visible, onDismiss = onClose, eyebrow = "Tus favoritas", title = "Frases guardadas") {
        val quotes = ids.mapNotNull(DailyQuotes::byId)
        if (quotes.isEmpty()) EmptyText("Todavía no guardas frases. Toca Guardar en la frase del día.")
        quotes.forEach { q ->
            Column(Modifier.fillMaxWidth().card().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(q.category.icon, contentDescription = null, tint = q.category.tint, modifier = Modifier.size(14.dp))
                    Eyebrow(q.category.label, q.category.tint, Modifier.weight(1f))
                    IconTap(Icons.Rounded.IosShare, "Compartir frase", { onShare(q) }, tint = C.muted, size = 18.dp)
                    IconTap(Icons.Rounded.BookmarkRemove, "Quitar de guardadas", { onRemove(q.id) }, tint = C.muted, size = 18.dp)
                }
                Text(q.text, color = C.text, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                if (q.author.isNotEmpty()) Text(q.author, color = C.muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun FeedEmpty(mode: FeedMode, onPublish: () -> Unit) {
    val following = mode == FeedMode.SIGUIENDO
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(110.dp).clip(CircleShape).background(C.surface), contentAlignment = Alignment.Center) { LockedInLogo(72.dp) }
        Eyebrow(if (following) "Tu círculo" else if (mode == FeedMode.DESCUBRIR) "Nada nuevo por ahora" else "Tu historia empieza aquí")
        Text(if (following) "Rodéate bien." else "Haz que cuente.", style = display(26.sp))
        Text(
            if (following) "Sigue a personas que te inspiren desde Inicio o Descubrir." else "Cada avance, por pequeño que sea, te acerca a tu propósito.",
            color = C.muted, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
        PillButton("Publica tu primer logro", onPublish, full = false, modifier = Modifier.padding(top = 8.dp))
    }
}

// MARK: - Detalle de logro

@Composable
fun PostDetailScreen(postId: String) {
    val vm: PostDetailViewModel = viewModel(key = "post-$postId") { PostDetailViewModel(postId) }
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val moderation = rememberModeration()
    val scope = rememberCoroutineScope()
    val post = vm.post
    val comments = vm.comments.filter { it.authorUid !in state.blocked }

    Column(Modifier.fillMaxSize().imePadding()) {
        StackHeader("Logro", onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp)) {
            when {
                vm.missing -> item { EmptyText("Esta publicación ya no está disponible.") }
                post == null -> item { Loading() }
                else -> {
                    item {
                        PostCard(
                            post = post,
                            liked = vm.liked,
                            onLike = vm::toggleLike,
                            isMine = post.authorUid == state.uid,
                            isFollowing = post.authorUid in state.following,
                            onToggleFollow = { scope.toggleFollow(post.authorUid) },
                            onMore = { moderation.openPostMenu(post, onDeleted = { nav.back() }) },
                        )
                    }
                    item {
                        Text("Comentarios · ${comments.size}", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 4.dp))
                    }
                    if (comments.isEmpty()) item { EmptyText("Sé el primero en reconocer este avance.") }
                    items(comments, key = { it.id }) { comment ->
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.tap { nav.user(comment.authorUid) }) { Avatar(comment.authorName, comment.authorPhotoURL, 32.dp) }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        comment.authorName, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).tap { nav.user(comment.authorUid) },
                                    )
                                    Text(timeAgo(comment.createdAtMs), color = C.faint, fontSize = 12.sp)
                                }
                                Text(comment.text, color = C.text, fontSize = 14.sp, lineHeight = 20.sp)
                            }
                            IconTap(Icons.Rounded.MoreHoriz, "Opciones del comentario", {
                                moderation.openCommentMenu(comment, postId) { vm.deleteComment(comment.id) }
                            }, tint = C.muted, size = 20.dp)
                        }
                    }
                }
            }
        }
        Divider()
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Avatar(state.profile?.nombre, state.profile?.photoURL, 34.dp)
            BasicTextField(
                value = vm.text,
                onValueChange = { vm.text = it },
                textStyle = TextStyle(color = C.text, fontSize = 14.sp),
                cursorBrush = SolidColor(C.accentText),
                maxLines = 4,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).border(1.dp, C.line, CircleShape),
                decorationBox = { inner ->
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                        if (vm.text.isEmpty()) Text("Escribe algo que sume…", color = C.faint, fontSize = 14.sp)
                        inner()
                    }
                },
            )
            val canSend = vm.text.isNotBlank() && !vm.sending
            Box(Modifier.heightIn(min = 44.dp).clickable(enabled = canSend, onClick = vm::send).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                if (vm.sending) CircularProgressIndicator(color = C.accentText, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text("Publicar", color = if (canSend) C.accentText else C.faint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    ModerationSheet(moderation)
}

// MARK: - Notificaciones

private val NotificationType.vector: ImageVector
    get() = when (this) {
        NotificationType.LIKE -> Icons.Rounded.Favorite
        NotificationType.COMMENT -> Icons.AutoMirrored.Rounded.Chat
        NotificationType.FOLLOW -> Icons.Rounded.Person
        NotificationType.CHALLENGE_JOIN -> Icons.Rounded.EmojiEvents
        NotificationType.CHALLENGE_PASS -> Icons.Rounded.Bolt
    }

private val NotificationType.badge: Color
    get() = when (this) {
        NotificationType.LIKE -> Color(0xFFFF3B4E)
        NotificationType.COMMENT -> Color(0xFF3B5BDB)
        NotificationType.FOLLOW -> Color(0xFF2C6A27)
        NotificationType.CHALLENGE_JOIN -> Color(0xFF6C4BB8)
        NotificationType.CHALLENGE_PASS -> Color(0xFFB7791F)
    }

@Composable
fun NotificacionesScreen(vm: NotificationsViewModel = viewModel()) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val visible = vm.notifications.filter { it.fromUid !in state.blocked }
    val unread = visible.filter { !it.read }
    val older = visible.filter { it.read }

    fun openNotification(n: AppNotification) {
        if (!n.read) vm.markRead(listOf(n.id))
        when {
            n.postId.isNotEmpty() -> nav.post(n.postId)
            n.challengeId.isNotEmpty() -> nav.reto(n.challengeId)
            else -> nav.user(n.fromUid)
        }
    }

    Column(Modifier.fillMaxSize()) {
        StackHeader("Notificaciones", onBack = { nav.back() }) {
            if (unread.isNotEmpty()) {
                Text(
                    "Marcar todas", color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).tap { vm.markRead(unread.map { it.id }) }.padding(horizontal = 10.dp, vertical = 10.dp),
                )
            }
        }
        if (vm.loading) {
            Loading()
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (vm.error.isNotEmpty()) item { EmptyText(vm.error) }
                if (unread.isNotEmpty()) item { GroupLabel("Nuevas · ${unread.size}") }
                items(unread, key = { it.id }) { n -> NotificationRow(n, onAvatar = { nav.user(n.fromUid) }, onOpen = { openNotification(n) }) }
                if (older.isNotEmpty()) item { GroupLabel("Anteriores") }
                items(older, key = { it.id }) { n -> NotificationRow(n, onAvatar = { nav.user(n.fromUid) }, onOpen = { openNotification(n) }) }
                if (vm.error.isEmpty() && visible.isEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp).padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.NotificationsNone, contentDescription = null, tint = C.muted, modifier = Modifier.size(40.dp))
                            Text("Todavía no hay nada aquí", color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Cuando alguien le dé like a tus logros, los comente, te siga o se una a tus retos, lo verás aquí.",
                                style = T.muted, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupLabel(text: String) {
    Text(text, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
private fun NotificationRow(n: AppNotification, onAvatar: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (n.read) Color.Transparent else C.surface).tap(onClick = onOpen).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (n.read) Color.Transparent else C.accentText))
        Box(Modifier.tap(onClick = onAvatar)) {
            Avatar(n.fromName, n.fromPhotoURL, 44.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp).size(22.dp).clip(CircleShape).background(C.bg).padding(2.dp)
                    .clip(CircleShape).background(n.type.badge),
                contentAlignment = Alignment.Center,
            ) { Icon(n.type.vector, contentDescription = null, tint = C.white, modifier = Modifier.size(11.dp)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                buildAnnotatedString {
                    append(n.message)
                    withStyle(SpanStyle(color = C.faint)) { append(" " + timeAgo(n.createdAtMs)) }
                },
                color = C.text, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = if (n.read) FontWeight.Normal else FontWeight.SemiBold,
            )
            if (n.detail.isNotEmpty()) Text(n.detail, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
