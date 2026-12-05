package com.lockedin.app.templates.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lockedin.app.models.Axis
import com.lockedin.app.models.FeedPost
import com.lockedin.app.models.communityById
import com.lockedin.app.models.timeAgo
import com.lockedin.app.templates.LocalNav
import com.lockedin.app.templates.theme.C
import com.lockedin.app.templates.theme.R
import com.lockedin.app.templates.theme.display
import com.lockedin.app.templates.theme.icon
import com.lockedin.app.templates.theme.tint

/** Arte para logros sin foto: curvas del color del eje sobre negro. */
@Composable
fun PostArtwork(axis: Axis, stat: String, modifier: Modifier = Modifier) {
    val color = axis.tint
    Box(modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0B0D0A)).clearAndSetSemantics {}) {
        Canvas(Modifier.matchParentSize()) {
            val sx = size.width / 400f
            val sy = size.height / 220f
            val hill = Path().apply {
                moveTo(0f, 150 * sy)
                cubicTo(66 * sx, 136 * sy, 82 * sx, 90 * sy, 147 * sx, 100 * sy)
                cubicTo(205 * sx, 108 * sy, 221 * sx, 172 * sy, 276 * sx, 154 * sy)
                cubicTo(319 * sx, 141 * sy, 343 * sx, 102 * sy, 400 * sx, 112 * sy)
                lineTo(400 * sx, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(hill, color.copy(alpha = 0.24f))
            val line = Path().apply {
                moveTo(0f, 190 * sy)
                cubicTo(73 * sx, 160 * sy, 105 * sx, 118 * sy, 164 * sx, 134 * sy)
                cubicTo(220 * sx, 149 * sy, 244 * sx, 184 * sy, 294 * sx, 164 * sy)
                cubicTo(338 * sx, 146 * sy, 366 * sx, 118 * sy, 400 * sx, 125 * sy)
            }
            drawPath(line, color.copy(alpha = 0.65f), style = Stroke(2.dp.toPx()))
            val center = Offset(320 * sx, 58 * sy)
            drawCircle(color.copy(alpha = 0.45f), 38.dp.toPx(), center, style = Stroke(1.dp.toPx()))
            drawCircle(color.copy(alpha = 0.2f), 64.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (stat.isNotEmpty()) Text(stat, style = display(46.sp), color = C.white, maxLines = 1)
            Text("LOGRO · ${axis.label.uppercase()}", color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        }
    }
}

/** Botón de reacción en forma de pastilla con su contador. */
@Composable
private fun ReactionButton(icon: ImageVector, label: String, count: Int, on: Boolean = false, onClick: () -> Unit) {
    val color = if (on) C.like else C.text
    Row(
        Modifier.height(38.dp).clip(CircleShape).background(if (on) C.like.copy(alpha = 0.14f) else C.surface2)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "$label: $count" }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Text("$count", color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** Logro como tarjeta: autor y eje, texto, arte (o foto) y barra de reacciones con contadores. */
@Composable
fun PostCard(
    post: FeedPost,
    liked: Boolean,
    onLike: () -> Unit,
    isMine: Boolean,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    /** false cuando ya estamos en el perfil del autor. */
    linkAuthor: Boolean = true,
    /** Menú "⋯" (reportar, bloquear o eliminar). Sin él no se muestra el botón. */
    onMore: (() -> Unit)? = null,
) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val axis = Axis.of(post.eje)
    val community = communityById(post.comunidad)

    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth().card(R.post).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(R.tile)).clickable(enabled = linkAuthor) { nav.user(post.authorUid) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Avatar(post.user, post.photoURL, 38.dp)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(post.user, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(13.dp))
                        Text(axis.label, color = axis.tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "· ${timeAgo(post.createdAtMs)}${community?.let { " · ${it.hashtag}" } ?: ""}",
                            color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (!isMine) {
                Box(
                    Modifier.height(30.dp).clip(CircleShape).border(1.dp, if (isFollowing) C.line else C.accent, CircleShape)
                        .clickable(role = Role.Button, onClick = onToggleFollow).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (isFollowing) "Siguiendo" else "Seguir", color = if (isFollowing) C.muted else C.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (onMore != null) IconTap(Icons.Rounded.MoreHoriz, "Más opciones", onMore, tint = C.muted, size = 22.dp)
        }

        Text(post.text, color = C.text, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)

        if (post.imageUrl.isNotBlank()) {
            Box(Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF101512))) {
                AsyncImage(model = post.imageUrl, contentDescription = "Foto del logro", contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                if (post.stat.isNotEmpty()) {
                    Text(post.stat, style = display(40.sp), color = C.white, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
                }
            }
        } else {
            PostArtwork(axis, post.stat)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReactionButton(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Me gusta", post.likes, liked, onLike)
            ReactionButton(Icons.Rounded.ChatBubbleOutline, "Comentarios", post.comments) { nav.post(post.id) }
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(C.surface2)
                    .clickable(role = Role.Button) { shareText(context, "${post.user} en Locked In (${post.eje}): ${post.text}") }
                    .semantics { contentDescription = "Compartir" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.IosShare, contentDescription = null, tint = C.text, modifier = Modifier.size(17.dp)) }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.height(38.dp).clip(CircleShape).background(C.accent)
                    .clickable(role = Role.Button) { nav.publicar(eje = post.eje, reto = true) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = C.white, modifier = Modifier.size(17.dp))
                Text("Retar", color = C.white, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(0.dp))
        }
    }
}
