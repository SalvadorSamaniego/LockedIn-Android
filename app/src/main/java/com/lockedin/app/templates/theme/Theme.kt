package com.lockedin.app.templates.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.app.models.Axis
import com.lockedin.app.models.QuoteCategory

/** Locked In — tokens del diseño nuevo (mismos valores que el canvas y la versión iOS). */
object C {
    val bg = Color(0xFF000000)
    val surface = Color(0xFF121212)
    val surface2 = Color(0xFF1C1C1E)
    val sheet = Color(0xFF161616)
    val dock = Color(0xFF141414)
    val line = Color(0xFF262626)
    val text = Color(0xFFF5F5F5)
    val muted = Color(0xFFA8A8A8)
    val faint = Color(0xFF8A8A8A)
    val accent = Color(0xFF6B7A38)
    val accentDeep = Color(0xFF1E2412)
    val accentText = Color(0xFFC9D39A)
    val like = Color(0xFFFF3B4E)
    val flame = Color(0xFFF2A541)
    val navyText = Color(0xFF9DB0D8)
    val danger = Color(0xFFFF6B6B)
    val dangerFill = Color(0xFF8E2A33)
    val white = Color(0xFFFFFFFF)
    val checkOff = Color(0xFF4A4A4A)
}

/** Radios: todo redondeado. */
object R {
    val tile = 18.dp
    val card = 22.dp
    val post = 26.dp
    val input = 16.dp
    val sheet = 28.dp
}

/** Títulos grandes (en el canvas: Space Grotesk; aquí la sans del sistema en negritas). */
fun display(size: TextUnit, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontSize = size, fontWeight = weight, letterSpacing = (-0.4).sp, color = C.text)

object T {
    val eyebrow = TextStyle(color = C.accentText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
    val body = TextStyle(color = C.text, fontSize = 14.sp, lineHeight = 20.sp)
    val muted = TextStyle(color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
    val h2 = TextStyle(color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
}

/** Color del eje en el diseño nuevo. */
val Axis.tint: Color
    get() = when (this) {
        Axis.FISICO, Axis.SOCIAL -> Color(0xFF9AAE52)
        Axis.ESPIRITUAL -> Color(0xFFB9C889)
        else -> Color(0xFF7F95C6)
    }

/** Ícono de línea del eje (reemplaza los emojis de la versión Expo en la interfaz). */
val Axis.icon: ImageVector
    get() = when (this) {
        Axis.FISICO -> Icons.Rounded.DirectionsRun
        Axis.MENTAL -> Icons.Rounded.Psychology
        Axis.SOCIAL -> Icons.Rounded.Groups
        Axis.PROFESIONAL -> Icons.Rounded.Work
        Axis.FINANCIERO -> Icons.Rounded.AccountBalanceWallet
        Axis.ESPIRITUAL -> Icons.Rounded.AutoAwesome
    }

/** Color e ícono de la categoría de la frase del día (Propósito usa los del centro). */
val QuoteCategory.tint: Color get() = axis?.tint ?: C.accentText
val QuoteCategory.icon: ImageVector get() = axis?.icon ?: Icons.Rounded.TrackChanges

@Composable
fun LockedInTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.accent,
            onPrimary = C.white,
            secondary = C.accentText,
            background = C.bg,
            onBackground = C.text,
            surface = C.surface,
            onSurface = C.text,
            surfaceVariant = C.surface2,
            outline = C.line,
            error = C.danger,
        ),
        typography = Typography(),
        content = content,
    )
}
