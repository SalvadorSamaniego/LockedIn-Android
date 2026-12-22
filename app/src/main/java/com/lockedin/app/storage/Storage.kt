package com.lockedin.app.storage

import com.lockedin.app.db.remote.AppwriteConfig
import com.lockedin.app.db.remote.AppwriteError
import com.lockedin.app.db.remote.Http
import com.lockedin.app.db.remote.Perm
import com.lockedin.app.db.remote.NetworkError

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
 * Fotos de logros en el bucket `fotos` de Appwrite. El archivo usa el mismo ID que el post;
 * cualquiera puede ver la foto (como en las redes sociales) y solo el autor la puede borrar.
 */
object Storage {
    private fun viewUrl(fileId: String) =
        "${AppwriteConfig.endpoint}/storage/buckets/${AppwriteConfig.BUCKET}/files/$fileId/view?project=${AppwriteConfig.project}"

    suspend fun uploadPostImage(uid: String, postId: String, jpeg: ByteArray): String = translateStorage {
        Http.upload(
            AppwriteConfig.BUCKET,
            postId,
            "$postId.jpg",
            jpeg,
            listOf(Perm.read(Perm.ANY), Perm.update(Perm.user(uid)), Perm.delete(Perm.user(uid))),
        )
        viewUrl(postId)
    }

    suspend fun deletePostImage(@Suppress("UNUSED_PARAMETER") uid: String, postId: String) {
        runCatching { Http.delete("/storage/buckets/${AppwriteConfig.BUCKET}/files/$postId") }
    }

    private suspend fun <T> translateStorage(block: suspend () -> T): T = try {
        block()
    } catch (e: NetworkError) {
        throw IllegalStateException("Revisa tu conexión: no se pudo subir la foto.")
    } catch (e: AppwriteError) {
        throw IllegalStateException("No se pudo subir la foto: ${e.message}")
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
