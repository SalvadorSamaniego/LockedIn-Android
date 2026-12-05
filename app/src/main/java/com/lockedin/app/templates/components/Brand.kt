package com.lockedin.app.templates.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** Logo LiN: candado con las letras adentro (viewBox 100×100, igual que lockedin-logo.tsx). */
@Composable
fun LockedInLogo(size: Dp = 64.dp, color: Color = Color.White, modifier: Modifier = Modifier) {
    val shackle = remember { PathParser().parsePathString("M29 38V28a21 21 0 0 1 42 0v10").toPath() }
    val measurer = rememberTextMeasurer()
    Canvas(modifier.size(size).semantics { contentDescription = "Locked In LiN" }) {
        val unit = this.size.width / 100f
        scale(unit, pivot = Offset.Zero) {
            drawPath(shackle, color, style = Stroke(width = 6f, cap = StrokeCap.Round))
            drawRoundRect(color, topLeft = Offset(14f, 36f), size = Size(72f, 54f), cornerRadius = CornerRadius(14f), style = Stroke(width = 5.5f))
        }
        listOf(Triple("L", 31f, 26f), Triple("i", 49f, 24f), Triple("N", 68f, 26f)).forEach { (letter, x, fontSize) ->
            val layout = measurer.measure(letter, TextStyle(color = color, fontSize = (fontSize * unit).toSp(), fontWeight = FontWeight.Black))
            drawText(layout, topLeft = Offset(x * unit - layout.size.width / 2f, 70f * unit - layout.firstBaseline))
        }
    }
}

fun initials(name: String?): String {
    val parts = name.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "?"
    return (parts[0].take(1) + (parts.getOrNull(1)?.take(1) ?: "")).uppercase()
}

private val avatarColors = listOf(0xFF3A4520, 0xFF2B3A5A, 0xFF4A3A22, 0xFF3B2A40, 0xFF223F3A, 0xFF4A2A2A)

/** Avatar redondo: foto o iniciales sobre un color estable por nombre. */
@Composable
fun Avatar(name: String?, uri: String?, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val tint = Color(avatarColors[name.orEmpty().sumOf { it.code } % avatarColors.size])
    Box(modifier.size(size).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
        Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp)
        if (!uri.isNullOrBlank()) {
            AsyncImage(model = uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        }
    }
}
