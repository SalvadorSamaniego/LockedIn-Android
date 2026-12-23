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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PublicarScreen(eje: String, reto: Boolean, comunidad: String) {
    val vm: PublishViewModel = viewModel(key = "publicar-$eje-$reto-$comunidad") { PublishViewModel(eje, reto, comunidad) }
    val state by Session.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.foto = uri }
    val myCommunities = COMMUNITIES.filter { it.id in state.profile?.comunidades.orEmpty() || it.id == vm.comunidad }
    val name = state.actor?.name.orEmpty()

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackCircle { nav.back() }
            Text("Nuevo logro", style = display(20.sp), modifier = Modifier.padding(start = 12.dp).weight(1f))
            Box(
                Modifier.heightIn(min = 44.dp).widthIn(min = 72.dp).clip(CircleShape)
                    .clickable(enabled = vm.ready && !vm.publicando, role = Role.Button) { vm.publish(context) { nav.back() } },
                contentAlignment = Alignment.Center,
            ) {
                if (vm.publicando) CircularProgressIndicator(color = C.accentText, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text("Publicar", color = if (vm.ready) C.accentText else C.faint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        Divider()

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(name, state.profile?.photoURL, 40.dp, colorIndex = state.profile?.avatarColor)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(name, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    BasicTextField(
                        value = vm.texto,
                        onValueChange = { vm.texto = it.take(280) },
                        textStyle = TextStyle(color = C.text, fontSize = 16.sp, lineHeight = 23.sp),
                        cursorBrush = SolidColor(C.accentText),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
                        decorationBox = { inner ->
                            Box {
                                if (vm.texto.isEmpty()) Text("¿Qué lograste hoy?", color = C.faint, fontSize = 16.sp)
                                inner()
                            }
                        },
                    )
                    Text("${vm.texto.length}/280", color = C.faint, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                }
            }

            PublishSection("¿A qué eje pertenece?") { AxisPicker(vm.eje) { vm.eje = it } }

            PublishSection("¿Quién puede verlo?") {
                // Opciones con animación: la elegida se rellena de verde claro y su ícono rebota con un giro.
                Column(Modifier.clip(RoundedCornerShape(R.card)).background(C.surface).padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Visibility.entries.forEachIndexed { i, v ->
                        val on = vm.visibility == v
                        val rowBg by androidx.compose.animation.animateColorAsState(if (on) C.accentDeep else Color.Transparent, label = "visBg")
                        Row(
                            Modifier.fillMaxWidth().springIn(i + 1).heightIn(min = 60.dp).clip(RoundedCornerShape(R.tile)).background(rowBg)
                                .tap { vm.visibility = v }.semantics { selected = on }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Icon(
                                when (v) {
                                    Visibility.PUBLICO -> Icons.Rounded.Public
                                    Visibility.AMIGOS -> Icons.Rounded.Group
                                    Visibility.SOLO_YO -> Icons.Rounded.Lock
                                },
                                contentDescription = null, tint = if (on) C.accent else C.muted,
                                modifier = Modifier.size(22.dp).popOnChange(on, 1.3f, enabled = on).turnOnChange(on, if (on) 360f else 0f),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(v.label, color = C.text, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold)
                                Text(v.sub, style = T.muted)
                            }
                            RadioDot(on)
                        }
                    }
                }
            }

            PublishSection("Publicar también en una comunidad") {
                if (vm.visibility == Visibility.PUBLICO) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Ninguna", vm.comunidad.isEmpty(), { vm.comunidad = "" })
                        myCommunities.forEach { c -> Chip(c.hashtag, vm.comunidad == c.id, { vm.comunidad = c.id }) }
                    }
                } else {
                    Text("Solo los logros públicos aparecen en las comunidades.", style = T.muted)
                }
            }

            PublishSection("Agregar foto (opcional)") {
                val foto = vm.foto
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(R.card))
                        .dashedBorder(foto == null)
                        .tap { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (foto != null) {
                        AsyncImage(model = foto, contentDescription = "Foto elegida", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(200.dp))
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = C.muted, modifier = Modifier.size(28.dp))
                            Text("Subir foto", color = C.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (foto != null) {
                    Text("Quitar foto", color = C.danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.tap { vm.foto = null }.padding(vertical = 8.dp))
                }
            }

            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp).fillMaxWidth().card().tap { vm.crearReto = !vm.crearReto }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconCircle(Icons.Rounded.Bolt, C.flame, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Crear un reto con esto", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text("Invita a tus amigos a lograrlo también", style = T.muted)
                }
                LiSwitch(vm.crearReto, { vm.crearReto = it })
            }
        }
    }
}

@Composable
private fun PublishSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Divider()
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, color = C.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

/** Borde punteado del área para subir foto. */
private fun Modifier.dashedBorder(show: Boolean): Modifier = if (!show) this else drawBehind {
    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f)))
    drawRoundRect(C.faint, style = stroke, cornerRadius = androidx.compose.ui.geometry.CornerRadius(R.card.toPx()))
}
