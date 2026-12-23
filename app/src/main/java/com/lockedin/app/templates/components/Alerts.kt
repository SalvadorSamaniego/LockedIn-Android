package com.lockedin.app.templates.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.app.templates.theme.C
import com.lockedin.app.templates.theme.R

/** Diálogo simple o de confirmación destructiva (antes Alert.alert / confirmAction). */
data class AlertSpec(
    val title: String,
    val message: String,
    val confirmText: String? = null,
    val onConfirm: (() -> Unit)? = null,
)

/**
 * Alertas globales: se pueden lanzar desde cualquier handler o pantalla y las muestra
 * [AlertHost], que vive una sola vez en la raíz.
 */
object Alerts {
    var current by mutableStateOf<AlertSpec?>(null)
        private set

    fun show(title: String, message: String = "") {
        current = AlertSpec(title, message)
    }

    fun confirm(title: String, message: String, confirmText: String, onConfirm: () -> Unit) {
        current = AlertSpec(title, message, confirmText, onConfirm)
    }

    fun dismiss() {
        current = null
    }

    /** Aviso corto abajo de la pantalla ("Perfil actualizado"); se va solo. */
    var toastText by mutableStateOf<String?>(null)
        private set
    var toastId by mutableStateOf(0)
        private set

    fun toast(text: String) {
        toastText = text
        toastId += 1
    }

    internal fun clearToast(id: Int) {
        if (id == toastId) toastText = null
    }
}

/** Muestra [Alerts.toast]: entra con resorte desde abajo y se va a los 2.6 s. */
@Composable
fun BoxScope.ToastHost() {
    val text = Alerts.toastText
    val id = Alerts.toastId
    LaunchedEffect(id) {
        if (text != null) {
            kotlinx.coroutines.delay(2600)
            Alerts.clearToast(id)
        }
    }
    AnimatedVisibility(
        visible = text != null,
        enter = slideInVertically(bouncy()) { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp),
    ) {
        Row(
            Modifier.clip(CircleShape).background(C.photo).padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = C.primaryContainer, modifier = Modifier.size(20.dp))
            Text(text ?: "", color = C.white, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun AlertHost() {
    val spec = Alerts.current ?: return
    AlertDialog(
        onDismissRequest = Alerts::dismiss,
        containerColor = C.sheet,
        shape = RoundedCornerShape(R.card),
        titleContentColor = C.text,
        textContentColor = C.muted,
        title = { Text(spec.title, fontWeight = FontWeight.Black, fontSize = 17.sp) },
        text = if (spec.message.isNotEmpty()) ({ Text(spec.message, fontSize = 14.sp, lineHeight = 20.sp) }) else null,
        confirmButton = {
            if (spec.onConfirm != null) {
                TextButton(onClick = { Alerts.dismiss(); spec.onConfirm?.invoke() }) {
                    Text(spec.confirmText ?: "Aceptar", color = C.danger, fontWeight = FontWeight.Black)
                }
            } else {
                TextButton(onClick = Alerts::dismiss) { Text("OK", color = C.accentText, fontWeight = FontWeight.Black) }
            }
        },
        dismissButton = if (spec.onConfirm != null) ({
            TextButton(onClick = Alerts::dismiss) { Text("Cancelar", color = C.muted, fontWeight = FontWeight.Bold) }
        }) else null,
    )
}

data class SheetOption(val label: String, val destructive: Boolean = false, val onPress: () -> Unit)
data class Sheet(val title: String, val message: String? = null, val options: List<SheetOption>)

/** Menú inferior (reportar, bloquear, eliminar…). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(sheet: Sheet?, onClose: () -> Unit) {
    if (sheet == null) return
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = state,
        containerColor = C.sheet,
        shape = RoundedCornerShape(topStart = R.sheet, topEnd = R.sheet),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 12.dp).width(40.dp).height(4.dp).background(C.checkOff, RoundedCornerShape(2.dp)))
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 8.dp)) {
            Text(sheet.title, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            sheet.message?.let {
                Text(it, color = C.muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            }
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                sheet.options.forEach { option ->
                    Text(
                        option.label,
                        color = if (option.destructive) C.danger else C.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onClose(); option.onPress() }
                            .padding(vertical = 15.dp),
                    )
                    HorizontalDivider(color = C.line)
                }
            }
            Box(
                Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .background(C.surface2, RoundedCornerShape(50))
                    .clickable(onClick = onClose)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Cancelar", color = C.muted, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold) }
            Spacer(Modifier.size(4.dp))
        }
    }
}

/** Compartir texto con el menú del sistema (antes Share.share). */
fun shareText(context: Context, message: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
