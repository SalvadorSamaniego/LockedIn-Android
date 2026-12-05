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

// MARK: - Explorar

@Composable
fun ExplorarScreen() {
    val nav = LocalNav.current
    val communities: CommunitiesViewModel = viewModel(key = "explorar-comunidades")
    val people: PeopleViewModel = viewModel()
    val challenges: ChallengesViewModel = viewModel(key = "explorar-retos")

    Column(Modifier.fillMaxSize()) {
        Text("Explorar", style = display(22.sp), modifier = Modifier.padding(start = 16.dp, top = 10.dp))
        when (nav.explore) {
            ExploreSegment.COMUNIDADES -> SearchBox(communities.search, { communities.search = it }, "Buscar comunidades o hashtags", Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            ExploreSegment.PERSONAS -> SearchBox(people.search, { people.search = it }, "Buscar personas por nombre", Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            ExploreSegment.TRENDING -> Spacer(Modifier.height(10.dp))
        }
        UnderlineTabs(ExploreSegment.entries, nav.explore, { it.label }, { nav.explore = it })
        Box(Modifier.weight(1f)) {
            when (nav.explore) {
                ExploreSegment.COMUNIDADES -> CommunitiesTab(communities)
                ExploreSegment.PERSONAS -> PeopleTab(people)
                ExploreSegment.TRENDING -> TrendingTab(challenges)
            }
        }
    }
    AchievementShareModal(challenges.checkIns.achievement) { challenges.checkIns.achievement = null }
}

@Composable
private fun CommunitiesTab(vm: CommunitiesViewModel) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val mine = state.profile?.comunidades.orEmpty()
    val joined = vm.joined(mine).filter(vm::matches)
    val discover = vm.discover(mine)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { ScreenTitle("Comunidades", "Crece en comunidad") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Explorar por eje", "Filtra tu feed")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Todos", vm.selectedAxis == null, { vm.selectedAxis = null })
                    Axis.entries.forEach { a ->
                        Chip(a.label, vm.selectedAxis == a, { vm.selectedAxis = if (vm.selectedAxis == a) null else a }, icon = a.icon, iconTint = a.tint)
                    }
                }
            }
        }
        if (joined.isNotEmpty()) {
            item { SectionTitle("Mis comunidades", "Personas que avanzan contigo", Modifier.padding(top = 6.dp)) }
            items(joined, key = { "mine-${it.id}" }) { c -> CommunityCard(c, vm.membersOf(c.id, mine), true, vm.busyId == c.id, { vm.toggleJoin(c) }) { nav.comunidad(c.id) } }
        }
        item { SectionTitle("Descubrir", "Las comunidades con más miembros", Modifier.padding(top = 6.dp)) }
        if (discover.isEmpty()) {
            item { EmptyText(if (vm.search.isNotEmpty() || vm.selectedAxis != null) "No hay más comunidades para este filtro." else "Ya eres parte de todas las comunidades.") }
        }
        items(discover, key = { it.id }) { c -> CommunityCard(c, vm.membersOf(c.id, mine), false, vm.busyId == c.id, { vm.toggleJoin(c) }) { nav.comunidad(c.id) } }
        item { DockSpacer() }
    }
}

@Composable
private fun CommunityCard(c: Community, members: Int?, isMember: Boolean, busy: Boolean, onJoin: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().card().tap(onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconCircle(c.axis.icon, c.axis.tint, size = 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(c.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${c.hashtag} · ${membersLabel(members)}", color = C.muted, fontSize = 12.sp)
            Text(c.description, style = T.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PillButton(if (isMember) "Miembro" else "Unirme", onJoin, kind = if (isMember) PillKind.SECONDARY else PillKind.PRIMARY, height = 34.dp, full = false, loading = busy)
    }
}

@Composable
private fun PeopleTab(vm: PeopleViewModel) {
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val list = vm.visible(state.blocked)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { ScreenTitle("Personas", "Ranking por puntos", Modifier.padding(bottom = 8.dp)) }
        when {
            vm.people == null -> item { Loading() }
            list.isEmpty() -> item { EmptyText(if (vm.search.isNotEmpty()) "Nadie coincide con tu búsqueda." else "Todavía no hay perfiles públicos.") }
        }
        itemsIndexed(list, key = { _, p -> p.uid }) { index, p ->
            val me = p.uid == state.uid
            val following = p.uid in state.following
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(R.tile)).tap { nav.user(p.uid) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${index + 1}", color = if (index < 3) C.accentText else C.faint, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
                Avatar(p.nombre, p.photoURL, 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(p.nombre, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${levelFor(p.puntos).name} · ${formatCount(p.puntos)} pts · ${effectiveStreak(p)} días", color = C.muted, fontSize = 12.sp)
                }
                if (!me) {
                    PillButton(
                        if (following) "Siguiendo" else "Seguir", { vm.follow(p.uid) },
                        kind = if (following) PillKind.SECONDARY else PillKind.PRIMARY, height = 34.dp, full = false, loading = vm.busyUid == p.uid,
                    )
                }
            }
        }
        item { DockSpacer() }
    }
}

/** Retos populares (también se usa en Avances › Retos cuando no tienes retos). */
@Composable
fun PopularChallengeCard(challenge: PublicChallenge, joined: Boolean, joining: Boolean, onJoin: () -> Unit) {
    val nav = LocalNav.current
    val info = challenge.info
    Column(
        Modifier.fillMaxWidth().card().tap(enabled = !challenge.template) { nav.reto(challenge.id) }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AxisTag(info.axis)
            Spacer(Modifier.weight(1f))
            Text("${info.durationDays} días", color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(info.name, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (info.description.isNotEmpty()) Text(info.description, style = T.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Groups, contentDescription = null, tint = C.muted, modifier = Modifier.size(16.dp))
            Text(
                if (challenge.participantCount == 0) "Sé el primero" else participantsLabel(challenge.participantCount),
                color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp).weight(1f),
            )
            PillButton(
                if (joined) "En curso" else "Unirme", onJoin, kind = if (joined) PillKind.SECONDARY else PillKind.PRIMARY,
                height = 34.dp, full = false, enabled = !joined, loading = joining,
            )
        }
    }
}

@Composable
private fun TrendingTab(vm: ChallengesViewModel) {
    val nav = LocalNav.current
    val mineIds = vm.myChallenges.map { it.id }.toSet()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ScreenTitle("Trending", "Retos populares")
                    Text("Únete y compite en el ranking", style = T.muted)
                }
            }
            items(vm.popular, key = { it.id }) { c ->
                PopularChallengeCard(c, c.id in mineIds, vm.joiningId == c.id) { vm.join(c) }
            }
            item { Spacer(Modifier.height(150.dp)) }
        }
        FloatingAddButton("Nuevo reto") { nav.retos(create = true) }
    }
}

// MARK: - Feed de comunidad

@Composable
fun ComunidadScreen(id: String) {
    val vm: CommunitiesViewModel = viewModel(key = "comunidad-$id")
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val moderation = rememberModeration()
    val scope = rememberCoroutineScope()
    val community = communityById(id)
    val mine = state.profile?.comunidades.orEmpty()
    LaunchedEffect(id) { vm.open(id) }

    Column(Modifier.fillMaxSize()) {
        StackHeader(community?.name ?: "Comunidad", onBack = { nav.back(com.lockedin.app.templates.Routes.EXPLORAR) })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (community != null) {
                item {
                    val isMember = community.id in mine
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            IconCircle(community.axis.icon, community.axis.tint, size = 64.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(community.name, style = display(20.sp))
                                Text("${community.hashtag} · ${membersLabel(vm.membersOf(community.id, mine))}", style = T.muted)
                            }
                        }
                        Text(community.description, style = T.body)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillButton(
                                if (isMember) "Miembro · Salir" else "Unirme", { vm.toggleJoin(community) }, Modifier.weight(1f),
                                kind = if (isMember) PillKind.SECONDARY else PillKind.PRIMARY, height = 42.dp, loading = vm.busyId == community.id,
                            )
                            PillButton(
                                "Publicar un logro aquí", { nav.publicar(eje = community.axis.label, comunidad = community.id) }, Modifier.weight(1f),
                                kind = PillKind.OUTLINE, height = 42.dp,
                            )
                        }
                    }
                }
            }
            val posts = vm.feedPosts?.filter { it.authorUid !in state.blocked }
            when {
                posts == null -> item { Loading() }
                posts.isEmpty() -> item { EmptyText("Aún no hay logros en esta comunidad. ¡Publica el primero!") }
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
        }
    }
    ModerationSheet(moderation)
}
