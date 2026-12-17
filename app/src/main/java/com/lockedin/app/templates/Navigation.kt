package com.lockedin.app.templates

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lockedin.app.auth.Session
import com.lockedin.app.models.needsOnboarding
import com.lockedin.app.reminders.ReminderSync
import com.lockedin.app.handlers.ModerationController
import com.lockedin.app.templates.components.ActionSheet
import com.lockedin.app.templates.components.AlertHost
import com.lockedin.app.templates.components.Avatar
import com.lockedin.app.templates.components.CreateActionModal
import com.lockedin.app.templates.components.LockedInLogo
import com.lockedin.app.templates.screens.AjustesScreen
import com.lockedin.app.templates.screens.AvancesScreen
import com.lockedin.app.templates.screens.BienvenidaScreen
import com.lockedin.app.templates.screens.ComunidadScreen
import com.lockedin.app.templates.screens.ExplorarScreen
import com.lockedin.app.templates.screens.FocusScreen
import com.lockedin.app.templates.screens.WeeklySummaryScreen
import com.lockedin.app.templates.screens.HomeScreen
import com.lockedin.app.templates.screens.LoginScreen
import com.lockedin.app.templates.screens.NotificacionesScreen
import com.lockedin.app.templates.screens.PerfilScreen
import com.lockedin.app.templates.screens.PostDetailScreen
import com.lockedin.app.templates.screens.PublicarScreen
import com.lockedin.app.templates.screens.RetoScreen
import com.lockedin.app.templates.screens.UserProfileScreen
import com.lockedin.app.templates.theme.C

/** Rutas (antes los archivos de src/app con Expo Router). */
object Routes {
    // Pestañas del dock
    const val INICIO = "inicio"
    const val EXPLORAR = "explorar"
    const val AVANCES = "avances"
    const val PERFIL = "perfil"

    // Pantallas apiladas (sin dock)
    const val NOTIFICACIONES = "notificaciones"
    const val PUBLICAR = "publicar?eje={eje}&reto={reto}&comunidad={comunidad}"
    const val COMUNIDAD = "comunidad/{id}"
    const val POST = "post/{id}"
    const val USER = "user/{uid}"
    const val RETO = "reto/{id}?nuevo={nuevo}"
    const val AJUSTES = "ajustes"
    const val ENFOQUE = "enfoque"
    const val RESUMEN = "resumen"

    val TABS = setOf(INICIO, EXPLORAR, AVANCES, PERFIL)
}

enum class ExploreSegment(val label: String) { COMUNIDADES("Comunidades"), PERSONAS("Personas"), TRENDING("Trending") }
enum class ProgressSegment(val label: String) { METAS("Metas"), RETOS("Retos"), EJES("6 Ejes") }

/** Navegación global, como `router` de Expo Router: cualquier componente la usa con LocalNav. */
class Nav(private val controller: NavHostController) {
    /** Segmento activo de Explorar y de Avances (se conserva al cambiar de pestaña). */
    var explore by mutableStateOf(ExploreSegment.COMUNIDADES)
    var progress by mutableStateOf(ProgressSegment.METAS)

    /** Formularios que se abren al llegar a Avances desde el botón Crear. */
    var openGoalForm by mutableStateOf(false)
    var openChallengeForm by mutableStateOf(false)

    fun tab(route: String) {
        controller.navigate(route) {
            popUpTo(controller.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun home() = tab(Routes.INICIO)
    fun profileTab() = tab(Routes.PERFIL)
    fun notifications() = controller.navigate(Routes.NOTIFICACIONES)

    fun ejes() {
        progress = ProgressSegment.EJES
        tab(Routes.AVANCES)
    }

    fun retos(create: Boolean = false) {
        progress = ProgressSegment.RETOS
        openChallengeForm = create
        tab(Routes.AVANCES)
    }

    fun metas(create: Boolean = false) {
        progress = ProgressSegment.METAS
        openGoalForm = create
        tab(Routes.AVANCES)
    }

    fun publicar(eje: String? = null, reto: Boolean = false, comunidad: String? = null) =
        controller.navigate("publicar?eje=${Uri.encode(eje.orEmpty())}&reto=$reto&comunidad=${Uri.encode(comunidad.orEmpty())}")

    fun comunidad(id: String) = controller.navigate("comunidad/${Uri.encode(id)}")
    fun post(id: String) = controller.navigate("post/${Uri.encode(id)}")

    /** Mi propio perfil abre la pestaña Perfil; el de otra persona, la pantalla pública. */
    fun user(uid: String) {
        if (uid.isEmpty()) return
        if (uid == Session.current.uid) profileTab() else controller.navigate("user/${Uri.encode(uid)}")
    }

    fun reto(id: String, nuevo: Boolean = false) = controller.navigate("reto/${Uri.encode(id)}?nuevo=$nuevo")
    fun ajustes() = controller.navigate(Routes.AJUSTES)
    fun enfoque() = controller.navigate(Routes.ENFOQUE) { launchSingleTop = true }
    fun resumen() = controller.navigate(Routes.RESUMEN) { launchSingleTop = true }

    fun back(fallback: String = Routes.INICIO) {
        if (!controller.popBackStack()) tab(fallback)
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("Nav no disponible") }

/** Raíz: decide entre login, bienvenida o la app (antes AuthRouter en _layout.tsx). */
@Composable
fun RootScreen(pendingChallengeId: String?, onChallengeOpened: () -> Unit) {
    val state by Session.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Box(Modifier.fillMaxSize().background(C.bg)) {
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = C.accentText, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            state.user == null -> LoginScreen()
            needsOnboarding(state.profile) -> BienvenidaScreen()
            else -> MainScaffold(pendingChallengeId, onChallengeOpened)
        }
        AlertHost()
    }

    val uid = state.user?.uid
    if (uid != null) {
        LaunchedEffect(uid) { ReminderSync.run(context) }
    }
}

@Composable
private fun MainScaffold(pendingChallengeId: String?, onChallengeOpened: () -> Unit) {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    var createOpen by rememberSaveable { mutableStateOf(false) }
    val backStack by controller.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    LaunchedEffect(pendingChallengeId) {
        if (pendingChallengeId != null) {
            nav.reto(pendingChallengeId)
            onChallengeOpened()
        }
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Box(Modifier.fillMaxSize().background(C.bg)) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                NavHost(controller, startDestination = Routes.INICIO) {
                    composable(Routes.INICIO) { HomeScreen() }
                    composable(Routes.EXPLORAR) { ExplorarScreen() }
                    composable(Routes.AVANCES) { AvancesScreen() }
                    composable(Routes.PERFIL) { PerfilScreen() }
                    composable(Routes.NOTIFICACIONES) { NotificacionesScreen() }
                    composable(
                        Routes.PUBLICAR,
                        arguments = listOf(
                            navArgument("eje") { type = NavType.StringType; defaultValue = "" },
                            navArgument("reto") { type = NavType.BoolType; defaultValue = false },
                            navArgument("comunidad") { type = NavType.StringType; defaultValue = "" },
                        ),
                    ) { entry ->
                        PublicarScreen(
                            eje = entry.arguments?.getString("eje").orEmpty(),
                            reto = entry.arguments?.getBoolean("reto") == true,
                            comunidad = entry.arguments?.getString("comunidad").orEmpty(),
                        )
                    }
                    composable(Routes.COMUNIDAD, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                        ComunidadScreen(entry.arguments?.getString("id").orEmpty())
                    }
                    composable(Routes.POST, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                        PostDetailScreen(entry.arguments?.getString("id").orEmpty())
                    }
                    composable(Routes.USER, arguments = listOf(navArgument("uid") { type = NavType.StringType })) { entry ->
                        UserProfileScreen(entry.arguments?.getString("uid").orEmpty())
                    }
                    composable(
                        Routes.RETO,
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("nuevo") { type = NavType.BoolType; defaultValue = false },
                        ),
                    ) { entry ->
                        RetoScreen(entry.arguments?.getString("id").orEmpty(), nuevo = entry.arguments?.getBoolean("nuevo") == true)
                    }
                    composable(Routes.AJUSTES) { AjustesScreen() }
                    composable(Routes.ENFOQUE) { FocusScreen() }
                    composable(Routes.RESUMEN) { WeeklySummaryScreen() }
                }
            }
            AnimatedVisibility(route in Routes.TABS, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Black))
                        .navigationBarsPadding(),
                ) {
                    FloatingDock(route, onTab = nav::tab, onCreate = { createOpen = true })
                }
            }
        }
        CreateActionModal(
            visible = createOpen,
            onClose = { createOpen = false },
            onPublish = { nav.publicar() },
            onChallenge = { nav.retos(create = true) },
            onGoal = { nav.metas(create = true) },
        )
    }
}

/** Dock flotante: la pestaña activa se expande con su nombre; Crear es el candado LiN al centro, redondo. */
@Composable
private fun FloatingDock(route: String?, onTab: (String) -> Unit, onCreate: () -> Unit) {
    val state by Session.state.collectAsStateWithLifecycle()
    Row(
        Modifier
            .padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 6.dp)
            .fillMaxWidth()
            .height(60.dp)
            .clip(CircleShape)
            .background(C.dock)
            .border(1.dp, C.line, CircleShape)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // El candado LiN siempre queda al centro: cada lado ocupa la misma mitad aunque una pestaña se expanda.
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DockItem(route == Routes.INICIO, "Inicio", { onTab(Routes.INICIO) }) { tint -> Icon(Icons.Rounded.Home, null, tint = tint, modifier = Modifier.size(22.dp)) }
            DockItem(route == Routes.EXPLORAR, "Explorar", { onTab(Routes.EXPLORAR) }) { tint -> Icon(Icons.Rounded.Search, null, tint = tint, modifier = Modifier.size(22.dp)) }
        }
        Box(
            Modifier.offset(y = (-18).dp).size(58.dp).clip(CircleShape).background(C.accent).border(4.dp, C.bg, CircleShape)
                .clickable(role = Role.Button, onClick = onCreate).semantics { contentDescription = "Crear" },
            contentAlignment = Alignment.Center,
        ) { LockedInLogo(38.dp, Color.White) }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            DockItem(route == Routes.AVANCES, "Avances", { onTab(Routes.AVANCES) }) { tint -> Icon(Icons.Rounded.BarChart, null, tint = tint, modifier = Modifier.size(22.dp)) }
            DockItem(route == Routes.PERFIL, "Perfil", { onTab(Routes.PERFIL) }) { tint ->
                Box(Modifier.size(26.dp).border(2.dp, if (route == Routes.PERFIL) tint else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    Avatar(state.profile?.nombre, state.profile?.photoURL, 20.dp)
                }
            }
        }
    }
}

@Composable
private fun DockItem(on: Boolean, label: String, onClick: () -> Unit, icon: @Composable (Color) -> Unit) {
    val tint = if (on) C.accentText else C.muted
    // Ancho fijo (sin texto que se expanda) para que el dock nunca se mueva al cambiar de pestaña.
    Box(
        Modifier.size(width = 56.dp, height = 44.dp).clip(CircleShape).background(if (on) C.accentDeep else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick).semantics { contentDescription = label; selected = on },
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

/** Espacio al final de las pantallas con dock para que el contenido no quede debajo. */
@Composable
fun DockSpacer() = Spacer(Modifier.height(110.dp))

/** Hoja de moderación (reportar, bloquear, eliminar) de una pantalla. */
@Composable
fun ModerationSheet(controller: ModerationController) {
    ActionSheet(controller.sheet, controller::close)
}

/** Se muestra en lugar de cerrar la app cuando no se pudo abrir la base de datos. */
@Composable
fun ConfigErrorScreen(message: String) {
    Box(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LockedInLogo(64.dp)
            Text("No se pudo abrir Locked In", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(message, color = C.danger, fontSize = 14.sp)
            Text("Cierra la app y vuelve a abrirla. Si sigue pasando, borra los datos de la app desde Ajustes del teléfono.", color = C.muted, fontSize = 14.sp)
        }
    }
}
