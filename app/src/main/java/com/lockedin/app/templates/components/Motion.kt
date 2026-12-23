package com.lockedin.app.templates.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

// MARK: - Formas expresivas (Material 3 Expressive)

/** Las formas del canvas: cada eje tiene la suya y los avatares usan "cookie". */
enum class ExpressiveKind { COOKIE, FLOWER, SUNNY, CLOVER, GEM, PUFFY, CIRCLE }

/** Forma polar: el radio cambia con el ángulo para dar bordes ondulados, pétalos o lóbulos. */
class ExpressiveShape(private val kind: ExpressiveKind) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rx = size.width / 2f
        val ry = size.height / 2f
        val path = Path()
        val n = 240
        for (k in 0..n) {
            val t = 2.0 * PI * k / n
            val r = radius(kind, t)
            val a = t - PI / 2
            val x = c.x + (rx * r * cos(a)).toFloat()
            val y = c.y + (ry * r * sin(a)).toFloat()
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    private fun radius(kind: ExpressiveKind, t: Double): Double = when (kind) {
        ExpressiveKind.COOKIE -> 0.92 - 0.08 * (0.5 - 0.5 * cos(9 * t))
        ExpressiveKind.FLOWER -> 0.82 + 0.18 * abs(cos(4 * t)).pow(0.7)
        ExpressiveKind.SUNNY -> 0.9 + 0.1 * cos(8 * t)
        ExpressiveKind.CLOVER -> 0.72 + 0.28 * abs(cos(2 * t)).pow(0.9)
        ExpressiveKind.GEM -> 0.9 + 0.1 * cos(5 * t)
        ExpressiveKind.PUFFY -> 0.86 + 0.14 * cos(6 * t).pow(2)
        ExpressiveKind.CIRCLE -> 1.0
    }
}

object ExprShapes {
    val cookie = ExpressiveShape(ExpressiveKind.COOKIE)
    val flower = ExpressiveShape(ExpressiveKind.FLOWER)
    val sunny = ExpressiveShape(ExpressiveKind.SUNNY)
    val clover = ExpressiveShape(ExpressiveKind.CLOVER)
    val gem = ExpressiveShape(ExpressiveKind.GEM)
    val puffy = ExpressiveShape(ExpressiveKind.PUFFY)
}

// MARK: - Movimiento

/** Resorte con rebote, el mismo de las animaciones del canvas. */
fun <T> bouncy() = spring<T>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)

/** Clic con efecto de resorte: se hunde al presionar y regresa rebotando. */
fun Modifier.springClick(enabled: Boolean = true, role: Role = Role.Button, pressedScale: Float = 0.93f, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = ripple(), enabled = enabled, role = role, onClick = onClick)
}

/** Giro lento e infinito (avatares y formas de los ejes). */
fun Modifier.slowSpin(durationMs: Int = 18_000, reverse: Boolean = false): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (reverse) -360f else 360f,
        animationSpec = infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    graphicsLayer { rotationZ = angle }
}

/** Flota de arriba abajo, suave (las formas de la pantalla de entrada). */
fun Modifier.floating(delayMs: Int = 0, distance: Float = 8f): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "float")
    val y by transition.animateFloat(
        initialValue = 0f,
        targetValue = -distance,
        animationSpec = infiniteRepeatable(tween(2000, delayMillis = delayMs, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse),
        label = "y",
    )
    graphicsLayer { translationY = y * density }
}

/** Entrada escalonada: aparece subiendo con resorte; [index] la retrasa 50 ms por elemento. */
fun Modifier.springIn(index: Int = 0, fromScale: Float = 0.92f): Modifier = composed {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index * 50L)
        progress.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * 18f * density
        val s = fromScale + (1f - fromScale) * p
        scaleX = s
        scaleY = s
    }
}

/** Rebote al cambiar [key] (corazón al dar apoyo, chip al elegirse). No rebota al aparecer. */
fun Modifier.popOnChange(key: Any?, peak: Float = 1.3f, enabled: Boolean = true): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val first = remember { mutableListOf(true) }
    LaunchedEffect(key) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        if (!enabled) return@LaunchedEffect
        launch {
            scale.snapTo(1f)
            scale.animateTo(peak, tween(120))
            scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
        }
    }
    graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Gira [degrees] cada vez que cambia [key] (engranaje, ícono de visibilidad). */
fun Modifier.turnOnChange(key: Any?, degrees: Float = 180f): Modifier = composed {
    val angle = remember { Animatable(0f) }
    val first = remember { mutableListOf(true) }
    LaunchedEffect(key) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        angle.animateTo(angle.value + degrees, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
    }
    graphicsLayer { rotationZ = angle.value }
}
