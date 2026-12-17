package com.lockedin.app.templates.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.lockedin.app.models.DailyQuote
import com.lockedin.app.templates.theme.C
import com.lockedin.app.templates.theme.icon
import com.lockedin.app.templates.theme.tint
import com.lockedin.app.templates.theme.R
import com.lockedin.app.templates.theme.T
import com.lockedin.app.templates.theme.display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class CreateAction(val title: String, val detail: String, val icon: ImageVector, val open: () -> Unit)

/** Menú del botón central "Crear" del dock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateActionModal(visible: Boolean, onClose: () -> Unit, onPublish: () -> Unit, onChallenge: () -> Unit, onGoal: () -> Unit) {
    if (!visible) return
    val actions = listOf(
        CreateAction("Publicar logro", "Comparte un avance con la comunidad.", Icons.Rounded.AddPhotoAlternate, onPublish),
        CreateAction("Crear reto", "Invita a otros a avanzar contigo.", Icons.Rounded.EmojiEvents, onChallenge),
        CreateAction("Nueva meta", "Convierte una intención en pasos concretos.", Icons.Rounded.TrackChanges, onGoal),
    )
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.sheet,
        shape = RoundedCornerShape(topStart = R.sheet, topEnd = R.sheet),
        scrimColor = Color.Black.copy(alpha = 0.7f),
        dragHandle = { SheetHandle() },
    ) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Eyebrow("Siguiente paso", C.muted)
                Text("¿Qué quieres crear?", color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            actions.forEach { action ->
                Divider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 68.dp).tap { onClose(); action.open() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconCircle(action.icon, C.text, size = 46.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(action.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(action.detail, style = T.muted)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = C.faint)
                }
            }
            PillButton("Cancelar", onClose, kind = PillKind.SECONDARY, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

data class Achievement(
    /** Línea pequeña de arriba, p. ej. "RETO COMPLETADO". */
    val kicker: String,
    /** Número o texto grande, p. ej. "30". */
    val big: String,
    /** Debajo del número, p. ej. "días seguidos". */
    val bigLabel: String,
    val title: String,
    val hashtag: String = "",
    val name: String = "",
)

/** Tarjeta 4:5 pensada para historias. Se captura como imagen y se comparte. */
@Composable
fun AchievementShareModal(achievement: Achievement?, onClose: () -> Unit) {
    if (achievement == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }
    val textMessage = "${achievement.kicker}: ${achievement.big} ${achievement.bigLabel} · ${achievement.title} ${achievement.hashtag} — Locked In"

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 5f)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .card(R.post, Color(0xFF0D1009), Color(0xFF2F3820)),
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val center = Offset(size.width * 0.85f, size.height * 0.08f)
                    drawCircle(C.accent.copy(alpha = 0.45f), radius = 80.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
                    drawCircle(C.accent.copy(alpha = 0.22f), radius = 130.dp.toPx(), center = center.copy(x = center.x - 50.dp.toPx()), style = Stroke(1.dp.toPx()))
                }
                Column(Modifier.matchParentSize().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LockedInLogo(28.dp)
                        Text("LOCKED IN", color = C.white, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    }
                    Column {
                        Eyebrow(achievement.kicker)
                        Text(achievement.big, style = display(92.sp), color = C.white, maxLines = 1)
                        Text(achievement.bigLabel, color = C.accentText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(achievement.title, color = C.white, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                        if (achievement.hashtag.isNotEmpty()) Text(achievement.hashtag, color = C.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(achievement.name, color = C.white, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Seis ejes. Un propósito.", color = C.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = "Compartir imagen",
                    loading = sharing,
                    onClick = {
                        sharing = true
                        scope.launch {
                            try {
                                shareImage(context, layer.toImageBitmap().asAndroidBitmap())
                            } catch (e: Exception) {
                                Alerts.show("No se pudo crear la imagen", "Puedes compartirlo como texto.")
                            } finally {
                                sharing = false
                            }
                        }
                    },
                )
                PillButton("Compartir como texto", { shareText(context, textMessage) }, kind = PillKind.SECONDARY)
                PillButton("Cerrar", onClose, kind = PillKind.GHOST, height = 44.dp)
            }
        }
    }
}

/** Frase del día como imagen 4:5 con el diseño de Locked In, lista para Instagram o WhatsApp. */
@Composable
fun QuoteShareModal(quote: DailyQuote?, onClose: () -> Unit) {
    if (quote == null) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var sharing by remember { mutableStateOf(false) }
    val author = if (quote.author.isEmpty()) "" else " — ${quote.author}"
    val textMessage = "Mi frase de hoy · ${quote.category.label}: \"${quote.text}\"$author · Locked In"

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .widthIn(max = 300.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 5f)
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                    .card(R.post, Color(0xFF0D1009), Color(0xFF2F3820)),
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val center = Offset(size.width * 0.1f, size.height * 0.95f)
                    drawCircle(C.accent.copy(alpha = 0.40f), radius = 90.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
                    drawCircle(C.accent.copy(alpha = 0.20f), radius = 140.dp.toPx(), center = center, style = Stroke(1.dp.toPx()))
                }
                Column(Modifier.matchParentSize().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LockedInLogo(28.dp)
                        Text("LOCKED IN", color = C.white, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(quote.category.icon, contentDescription = null, tint = quote.category.tint, modifier = Modifier.size(16.dp))
                            Eyebrow("Frase de hoy · ${quote.category.label}", quote.category.tint)
                        }
                        Text("“${quote.text}”", style = display(24.sp, FontWeight.SemiBold), color = C.white, lineHeight = 30.sp)
                        if (quote.author.isNotEmpty()) Text(quote.author, color = C.accentText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text("Seis ejes. Un propósito.", color = C.muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Column(Modifier.widthIn(max = 300.dp).fillMaxWidth().padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = "Compartir imagen",
                    loading = sharing,
                    onClick = {
                        sharing = true
                        scope.launch {
                            try {
                                shareImage(context, layer.toImageBitmap().asAndroidBitmap(), "frase")
                            } catch (e: Exception) {
                                Alerts.show("No se pudo crear la imagen", "Puedes compartirla como texto.")
                            } finally {
                                sharing = false
                            }
                        }
                    },
                )
                PillButton("Compartir como texto", { shareText(context, textMessage) }, kind = PillKind.SECONDARY)
                PillButton("Cerrar", onClose, kind = PillKind.GHOST, height = 44.dp)
            }
        }
    }
}

internal suspend fun shareImage(context: Context, bitmap: Bitmap, prefix: String = "logro") {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, "$prefix-${System.currentTimeMillis()}.png").also { file ->
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
