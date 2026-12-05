package com.lockedin.app.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.lockedin.app.db.Db
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Fotos de logros. POR AHORA se guardan en el almacenamiento privado del teléfono,
 * bajo `files/posts/{uid}/{postId}.jpg` (misma ruta que en Firebase Storage), y el
 * post guarda la ruta file:// que Coil sabe mostrar.
 */
object Storage {
    private fun postImagePath(uid: String, postId: String) = "posts/$uid/$postId.jpg"

    private fun fileFor(uid: String, postId: String) = File(Db.context.filesDir, postImagePath(uid, postId))

    suspend fun uploadPostImage(uid: String, postId: String, jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        val file = fileFor(uid, postId)
        file.parentFile?.mkdirs()
        file.writeBytes(jpeg)
        Uri.fromFile(file).toString()
    }

    suspend fun deletePostImage(uid: String, postId: String) {
        withContext(Dispatchers.IO) { runCatching { fileFor(uid, postId).delete() } }
    }

    /**
     * Lee la foto elegida, la reduce a 1600 px como máximo y la comprime a JPEG 70
     * (lo mismo que `quality: 0.7` del image picker de Expo).
     */
    suspend fun compressImage(context: Context, uri: Uri, maxSide: Int = 1600): ByteArray = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("No se pudo leer la imagen.")
        // Las fotos de cámara traen la orientación en EXIF: se aplica para que no salgan de lado.
        val degrees = resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees.toFloat())
        }
        val bitmap = if (scale < 1f || degrees != 0) {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        } else {
            decoded
        }
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
            out.toByteArray()
        }
    }
}
