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
import androidx.compose.material3.lightColorScheme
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

/**
 * Locked In — tokens del diseño Material 3 Expressive (claro, verde).
 * Son los mismos valores que el canvas y que la versión iOS.
 */
object C {
    // Superficies
    val bg = Color(0xFFF7FBF1)
    val surface = Color(0xFFF1F5EB)
    val surface2 = Color(0xFFE5E9DF)
    val sheet = Color(0xFFF7FBF1)
    val dock = Color(0xFFFFFFFF)
    val line = Color(0xFFDDE3D6)

    // Texto
    val text = Color(0xFF191D17)
    val muted = Color(0xFF42493F)
    val faint = Color(0xFF72796F)

    // Verde
    val accent = Color(0xFF2C6A27)
    val accentDeep = Color(0xFFD6E8CD)
    val accentText = Color(0xFF2C6A27)
    val primaryContainer = Color(0xFFADF49F)
    val onPrimaryContainer = Color(0xFF002204)
    val onSecondaryContainer = Color(0xFF121F0E)
    val tertiaryContainer = Color(0xFFBCEBEC)

    // Acentos
    val like = Color(0xFFE53935)
    val flame = Color(0xFFE8710A)
    val navyText = Color(0xFF3F5FA8)
    val danger = Color(0xFFBA1A1A)
    val dangerFill = Color(0xFFBA1A1A)
    val white = Color(0xFFFFFFFF)
    val checkOff = Color(0xFF72796F)

    /** Fondo oscuro para fotos y portadas sin imagen. */
    val photo = Color(0xFF2E312D)
}

/** Radios: todo muy redondeado (Material 3 Expressive). */
object R {
    val tile = 22.dp
    val card = 28.dp
    val post = 32.dp
    val input = 20.dp
    val sheet = 32.dp
}

/** Títulos grandes: sans del sistema en Black, como el canvas (Roboto Flex ancha). */
fun display(size: TextUnit, weight: FontWeight = FontWeight.Black) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontSize = size, fontWeight = weight, letterSpacing = (-0.3).sp, color = C.text)

object T {
    val eyebrow = TextStyle(color = C.accentText, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
    val body = TextStyle(color = C.text, fontSize = 14.sp, lineHeight = 20.sp)
    val muted = TextStyle(color = C.muted, fontSize = 13.sp, lineHeight = 18.sp)
    val h2 = TextStyle(color = C.text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
}

/** Color del eje (íconos y texto) sobre fondo claro. */
val Axis.tint: Color
    get() = when (this) {
        Axis.FISICO -> Color(0xFF2C6A27)
        Axis.MENTAL -> Color(0xFF6750A4)
        Axis.SOCIAL -> Color(0xFF006A6A)
        Axis.PROFESIONAL -> Color(0xFF8B5000)
        Axis.FINANCIERO -> Color(0xFF7A5900)
        Axis.ESPIRITUAL -> Color(0xFF3B6939)
    }

/** Fondo tonal del eje (las formas expresivas y las tarjetas de cada eje). */
val Axis.container: Color
    get() = when (this) {
        Axis.FISICO -> Color(0xFFADF49F)
        Axis.MENTAL -> Color(0xFFE8DDFF)
        Axis.SOCIAL -> Color(0xFFBCEBEC)
        Axis.PROFESIONAL -> Color(0xFFFFDCC4)
        Axis.FINANCIERO -> Color(0xFFFFE08A)
        Axis.ESPIRITUAL -> Color(0xFFD6E8CD)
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
        colorScheme = lightColorScheme(
            primary = C.accent,
            onPrimary = C.white,
            primaryContainer = C.primaryContainer,
            onPrimaryContainer = C.onPrimaryContainer,
            secondary = C.accentText,
            secondaryContainer = C.accentDeep,
            onSecondaryContainer = C.onSecondaryContainer,
            tertiaryContainer = C.tertiaryContainer,
            background = C.bg,
            onBackground = C.text,
            surface = C.bg,
            onSurface = C.text,
            surfaceVariant = C.surface2,
            onSurfaceVariant = C.muted,
            surfaceContainerLow = C.surface,
            surfaceContainer = Color(0xFFEBEFE5),
            surfaceContainerHigh = C.surface2,
            outline = C.faint,
            outlineVariant = Color(0xFFC2C8BC),
            error = C.danger,
        ),
        typography = Typography(),
        content = content,
    )
}
