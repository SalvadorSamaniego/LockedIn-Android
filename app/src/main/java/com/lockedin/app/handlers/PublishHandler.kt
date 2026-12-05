package com.lockedin.app.handlers

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lockedin.app.auth.Session
import com.lockedin.app.models.Axis
import com.lockedin.app.models.NewPost
import com.lockedin.app.models.Posts
import com.lockedin.app.models.UploadFailedException
import com.lockedin.app.models.Visibility
import com.lockedin.app.models.communityById
import com.lockedin.app.storage.Storage
import com.lockedin.app.templates.components.Alerts
import kotlinx.coroutines.launch

/** Publicar un logro (texto, eje, visibilidad, comunidad y foto opcional). */
class PublishViewModel(initialEje: String, initialReto: Boolean, initialComunidad: String) : ViewModel() {
    var eje by mutableStateOf(Axis.orNull(initialEje))
    var texto by mutableStateOf("")
    var visibility by mutableStateOf(Visibility.PUBLICO)
    var foto by mutableStateOf<Uri?>(null)
    var crearReto by mutableStateOf(initialReto)
    var comunidad by mutableStateOf(communityById(initialComunidad)?.id.orEmpty())
    var publicando by mutableStateOf(false)
        private set

    val ready: Boolean get() = texto.isNotBlank() && eje != null

    fun publish(context: Context, onDone: () -> Unit) {
        val selectedAxis = eje
        if (texto.isBlank() || selectedAxis == null) {
            Alerts.show("Completa tu logro", "Escribe qué lograste y selecciona uno de los seis ejes.")
            return
        }
        val user = Session.current.user
        if (user == null) {
            Alerts.show("Sesión requerida", "Inicia sesión para publicar un logro.")
            return
        }
        publicando = true
        viewModelScope.launch {
            try {
                val image = foto?.let {
                    try {
                        Storage.compressImage(context, it)
                    } catch (e: Exception) {
                        throw UploadFailedException()
                    }
                }
                Posts.publish(
                    user,
                    NewPost(
                        text = texto.trim(),
                        eje = selectedAxis,
                        visibility = visibility,
                        retoIncluido = crearReto,
                        image = image,
                        comunidad = if (visibility == Visibility.PUBLICO) comunidad else "",
                    ),
                )
                texto = ""
                eje = null
                foto = null
                crearReto = false
                comunidad = ""
                Alerts.show("Logro publicado", "Tu avance ya está en el feed.")
                onDone()
            } catch (e: UploadFailedException) {
                Alerts.show("No se pudo publicar", "La foto no se pudo subir. Puedes quitarla y publicar solo el texto, o revisar que Firebase Storage esté activo.")
            } catch (e: Exception) {
                Alerts.show("No se pudo publicar", "Revisa tu conexión e inténtalo de nuevo.")
            } finally {
                publicando = false
            }
        }
    }
}
