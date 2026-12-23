package com.lockedin.app.templates.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.app.models.Axis
import com.lockedin.app.templates.theme.C
import com.lockedin.app.templates.theme.R
import com.lockedin.app.templates.theme.T
import com.lockedin.app.templates.theme.display
import com.lockedin.app.templates.theme.container
import com.lockedin.app.templates.theme.icon
import com.lockedin.app.templates.theme.tint

// MARK: - Modificadores

fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier = clickable(enabled = enabled, onClick = onClick)

/** Caja base de la app: fondo, borde de 1 dp y esquinas muy redondeadas. */
fun Modifier.card(radius: Dp = R.card, background: Color = C.surface, border: Color = C.line): Modifier {
    val shape = RoundedCornerShape(radius)
    return clip(shape).background(background, shape).border(1.dp, border, shape)
}

@Composable
fun Divider(color: Color = C.line) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun Eyebrow(text: String, color: Color = C.accentText, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = T.eyebrow.copy(color = color), modifier = modifier)
}

/** Ícono dentro de un círculo gris. */
@Composable
fun IconCircle(icon: ImageVector, tint: Color, size: Dp = 44.dp, background: Color = C.surface2, iconSize: Dp = size * 0.46f) {
    Box(Modifier.size(size).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Botón de ícono de 44 dp (área táctil mínima). */
@Composable
fun IconTap(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = C.text, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size)) }
}

// MARK: - Botones

enum class PillKind { PRIMARY, SECONDARY, OUTLINE, DANGER, GHOST, WHITE }

/** Botón en forma de pastilla (todos los botones de la app). */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: PillKind = PillKind.PRIMARY,
    height: Dp = 48.dp,
    full: Boolean = true,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    textColor: Color? = null,
) {
    val (bg, fg, border) = when (kind) {
        PillKind.PRIMARY -> Triple(C.accent, C.white, Color.Transparent)
        PillKind.SECONDARY -> Triple(C.accentDeep, C.onSecondaryContainer, Color.Transparent)
        PillKind.OUTLINE -> Triple(Color.Transparent, C.text, C.line)
        PillKind.DANGER -> Triple(C.dangerFill, C.white, Color.Transparent)
        PillKind.GHOST -> Triple(Color.Transparent, C.muted, Color.Transparent)
        PillKind.WHITE -> Triple(C.white, C.text, C.line)
    }
    val color = textColor ?: fg
    Row(
        modifier
            .then(if (full) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = height)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .springClick(enabled = enabled && !loading, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
            if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(text, color = color, fontSize = if (height < 40.dp) 13.sp else 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Pastilla seleccionable (ejes, duración, filtros, visibilidad). Seleccionada = blanca. */
@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    enabled: Boolean = true,
) {
    // Elegida: verde claro con palomita que entra girando; sin elegir: contorno y su ícono.
    val bg by animateColorAsState(if (selected) C.accentDeep else Color.Transparent, label = "chipBg")
    Row(
        modifier
            .popOnChange(selected, peak = 1.08f, enabled = selected)
            .heightIn(min = 36.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (selected) Color.Transparent else C.line, CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .springClick(enabled = enabled, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            selected -> Icon(Icons.Rounded.Check, contentDescription = null, tint = C.onSecondaryContainer, modifier = Modifier.size(16.dp).turnOnChange(selected, 360f))
            icon != null -> Icon(icon, contentDescription = null, tint = iconTint ?: C.text, modifier = Modifier.size(15.dp))
        }
        Text(label, color = if (selected) C.onSecondaryContainer else C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Selector de eje con pastillas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AxisPicker(selected: Axis?, onSelect: (Axis) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Axis.entries.forEach { axis ->
            Chip(axis.label, selected == axis, { onSelect(axis) }, icon = axis.icon, iconTint = axis.tint)
        }
    }
}

/** Botón flotante blanco ("Nueva meta", "Nuevo reto"), por encima del dock. */
@Composable
fun BoxScope.FloatingAddButton(text: String, onClick: () -> Unit) {
    PillButton(
        text, onClick, kind = PillKind.WHITE, full = false, icon = Icons.Rounded.Add,
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 96.dp),
    )
}

// MARK: - Ejes y progreso

@Composable
fun AxisTag(axis: Axis, modifier: Modifier = Modifier) {
    Row(
        modifier.height(28.dp).clip(CircleShape).background(axis.container).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(axis.icon, contentDescription = null, tint = axis.tint, modifier = Modifier.size(14.dp))
        Text(axis.label, color = axis.tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ProgressBar(percent: Int, color: Color = C.accentText, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(C.line)) {
        Box(Modifier.fillMaxWidth(percent.coerceIn(0, 100) / 100f).height(height).clip(CircleShape).background(color))
    }
}

/** Anillo de progreso con el ícono del eje al centro. */
@Composable
fun AxisRing(axis: Axis, percent: Int, size: Dp = 64.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 3.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(C.surface2, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(axis.tint, -90f, 360f * percent.coerceIn(0, 100) / 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        IconCircle(axis.icon, axis.tint, size = size - 14.dp, iconSize = size * 0.3f)
    }
}

/** Avatar al centro con los 6 ejes alrededor: cada segmento se llena según su %. */
@Composable
fun AxisWheel(name: String, photoURL: String, percents: Map<Axis, Int>, size: Dp = 168.dp, avatarSize: Dp = 104.dp, colorIndex: Int? = null) {
    Box(Modifier.size(size).semantics { contentDescription = "Progreso de los 6 ejes" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 6.dp.toPx()
            val inset = 6.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            Axis.entries.forEachIndexed { index, axis ->
                val start = -90f + index * 60f + 5f
                drawArc(C.line, start, 50f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val pct = percents[axis] ?: 0
                if (pct > 0) {
                    drawArc(axis.tint, start, maxOf(50f * pct / 100f, 2f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
        Avatar(name, photoURL, avatarSize, colorIndex = colorIndex)
    }
}

// MARK: - Campos

/** Campo de texto redondeado con etiqueta arriba. */
@Composable
fun FieldBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    password: Boolean = false,
    multiline: Boolean = false,
    minHeight: Dp = 48.dp,
    limit: Int? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    var shown by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(if (focused) C.accent else C.line, label = "fieldBorder")
    val fieldBg by animateColorAsState(if (focused) C.white else C.surface, label = "fieldBg")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (label.isNotEmpty()) FieldLabel(label, color = if (focused) C.accent else C.muted)
        BasicTextField(
            interactionSource = source,
            value = value,
            onValueChange = { onValueChange(if (limit != null) it.take(limit) else it) },
            singleLine = !multiline,
            enabled = enabled,
            textStyle = TextStyle(color = C.text, fontSize = 15.sp, lineHeight = 21.sp),
            cursorBrush = SolidColor(C.accentText),
            visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
            modifier = Modifier.fillMaxWidth().heightIn(min = minHeight)
                .clip(RoundedCornerShape(R.input)).background(fieldBg)
                .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(R.input)),
            decorationBox = { inner ->
                Row(verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 15.dp),
                        contentAlignment = if (multiline) Alignment.TopStart else Alignment.CenterStart,
                    ) {
                        if (value.isEmpty()) Text(placeholder, color = C.faint, fontSize = 15.sp, lineHeight = 21.sp)
                        inner()
                    }
                    if (password) {
                        // Ojo para mostrar u ocultar la contraseña; el ícono cambia con un giro.
                        Box(
                            Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { shown = !shown }
                                .semantics { contentDescription = if (shown) "Ocultar contraseña" else "Mostrar contraseña" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (shown) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, contentDescription = null,
                                tint = if (shown) C.accent else C.muted, modifier = Modifier.size(22.dp).popOnChange(shown, 1.25f),
                            )
                        }
                    }
                }
            },
        )
        if (limit != null && multiline) {
            Text("${value.length}/$limit", color = C.faint, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier, color: Color = C.muted) {
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
fun SearchBox(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().height(42.dp).clip(CircleShape).background(C.surface2).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = C.muted, modifier = Modifier.size(20.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = C.text, fontSize = 15.sp),
            cursorBrush = SolidColor(C.accentText),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, color = C.muted, fontSize = 15.sp, maxLines = 1)
                    inner()
                }
            },
        )
        if (value.isNotEmpty()) IconTap(Icons.Rounded.Cancel, "Limpiar", { onValueChange("") }, tint = C.faint, size = 18.dp)
    }
}

@Composable
fun LiSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.white,
            checkedTrackColor = C.accent,
            checkedBorderColor = C.accent,
            uncheckedThumbColor = C.muted,
            uncheckedTrackColor = C.surface2,
            uncheckedBorderColor = C.line,
        ),
    )
}

/** Casilla redonda de selección. */
@Composable
fun CheckCircle(on: Boolean, size: Dp = 24.dp) {
    Box(
        Modifier.size(size).popOnChange(on, 1.2f, enabled = on).clip(CircleShape).background(if (on) C.accent else Color.Transparent)
            .border(1.5.dp, if (on) C.accent else C.checkOff, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = C.white, modifier = Modifier.size(size * 0.6f)) }
}

/** Botón de opción única. */
@Composable
fun RadioDot(on: Boolean) {
    val dot by animateFloatAsState(if (on) 1f else 0f, bouncy(), label = "radio")
    val ring by animateColorAsState(if (on) C.accentText else C.checkOff, label = "ring")
    Box(
        Modifier.size(22.dp).graphicsLayer { val s = 1f + dot * 0.08f; scaleX = s; scaleY = s }.border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(12.dp).graphicsLayer { scaleX = dot; scaleY = dot }.clip(CircleShape).background(C.accentText))
    }
}

// MARK: - Pestañas

/** Pestañas de texto subrayadas (Inicio · Siguiendo · Descubrir, Explorar, Avances). */
@Composable
fun <T> UnderlineTabs(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val on = option == selected
                Column(
                    Modifier.weight(1f).clickable(role = Role.Tab) { onSelect(option) }.semantics { this.selected = on },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                        Text(label(option), color = if (on) C.accentText else C.muted, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
                    }
                    Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(3.dp).clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(if (on) C.accent else Color.Transparent))
                }
            }
        }
        Divider()
    }
}

/** Pestañas en forma de pastilla (Activas · Completadas · Privadas, Logros · Retos · Metas). */
@Composable
fun <T> ChipTabs(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option -> Chip(label(option), option == selected, { onSelect(option) }) }
    }
}

// MARK: - Bloques de texto

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = T.h2)
            if (subtitle != null) Text(subtitle, style = T.muted)
        }
        trailing()
    }
}

@Composable
fun ScreenTitle(eyebrow: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Eyebrow(eyebrow, C.muted)
        Text(title, style = display(28.sp))
    }
}

@Composable
fun EmptyCard(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().card().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = C.accentText, modifier = Modifier.size(30.dp))
        Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(text, style = T.muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text, color = C.muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp),
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.TopCenter) {
        CircularProgressIndicator(color = C.accentText, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
    }
}

/** Encabezado de pantallas apiladas: volver · título · acción opcional. */
@Composable
fun StackHeader(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Column {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BackCircle(onBack)
            Spacer(Modifier.width(10.dp))
            Text(title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            trailing()
        }
        Divider()
    }
}

/** Botón de regresar: círculo verde claro con flecha (Material 3 Expressive). */
@Composable
fun BackCircle(onBack: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(C.accentDeep).springClick(onClick = onBack).semantics { contentDescription = "Volver" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = C.onSecondaryContainer, modifier = Modifier.size(22.dp)) }
}

/** Hoja inferior de formulario: eyebrow, título y cerrar (nueva meta, crear reto, registrar avance). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    eyebrow: String,
    title: String,
    showClose: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.sheet,
        shape = RoundedCornerShape(topStart = R.sheet, topEnd = R.sheet),
        dragHandle = { SheetHandle() },
    ) {
        Column(
            Modifier.padding(horizontal = 18.dp).navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Eyebrow(eyebrow)
                    Text(title, style = display(24.sp))
                }
                if (showClose) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(C.surface2).clickable(onClick = onDismiss).semantics { contentDescription = "Cerrar" }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = C.text, modifier = Modifier.size(18.dp))
                    }
                }
            }
            content()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun SheetHandle() {
    Box(Modifier.padding(top = 10.dp, bottom = 12.dp).width(40.dp).height(4.dp).background(C.checkOff, CircleShape))
}

/**
 * Seguir / Siguiendo: "Seguir" en verde claro; "Siguiendo" con contorno y palomita.
 * Rebota al tocarlo y la palomita entra girando.
 */
@Composable
fun FollowPill(following: Boolean, onClick: () -> Unit, height: Dp = 34.dp, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (following) Color.Transparent else C.accentDeep, label = "followBg")
    Row(
        modifier
            .popOnChange(following, 1.1f)
            .height(height)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (following) C.faint else Color.Transparent, CircleShape)
            .springClick(onClick = onClick)
            .semantics { selected = following }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (following) Icon(Icons.Rounded.Check, contentDescription = null, tint = C.text, modifier = Modifier.size(16.dp).turnOnChange(following, 360f))
        Text(if (following) "Siguiendo" else "Seguir", color = if (following) C.text else C.onSecondaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
