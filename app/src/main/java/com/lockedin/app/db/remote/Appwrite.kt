package com.lockedin.app.db.remote

import android.content.Context
import android.content.SharedPreferences
import com.lockedin.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/*
 * Conexión con Appwrite Cloud por REST (sin el SDK, para no depender de su versión de Kotlin).
 * La sesión vive en una cookie que Appwrite pone al iniciar sesión; se guarda en el teléfono
 * para que la sesión siga abierta al cerrar la app.
 */

object AppwriteConfig {
    val endpoint: String = BuildConfig.APPWRITE_ENDPOINT.trimEnd('/')
    val project: String = BuildConfig.APPWRITE_PROJECT
    const val DATABASE = "lockedin"
    const val BUCKET = "fotos"
}

/** Error que devuelve Appwrite ({ message, code, type }). */
class AppwriteError(message: String, val code: Int, val type: String) : Exception(message)

/** Cookies de sesión guardadas en SharedPreferences. */
internal class PersistentCookieJar(private val prefs: SharedPreferences) : CookieJar {
    private val lock = Any()
    private val cookies = mutableMapOf<String, Cookie>()

    init {
        val base = AppwriteConfig.endpoint.toHttpUrl()
        prefs.getStringSet("cookies", emptySet()).orEmpty().forEach { raw ->
            Cookie.parse(base, raw)?.let { cookies[key(it)] = it }
        }
    }

    private fun key(c: Cookie) = "${c.domain}|${c.path}|${c.name}"

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = synchronized(lock) {
        cookies.forEach { c ->
            if (c.expiresAt < System.currentTimeMillis()) this.cookies.remove(key(c)) else this.cookies[key(c)] = c
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        cookies.values.filter { it.expiresAt > now && it.matches(url) }
    }

    fun clear() = synchronized(lock) {
        cookies.clear()
        persist()
    }

    private fun persist() {
        prefs.edit().putStringSet("cookies", cookies.values.map { it.toString() }.toSet()).apply()
    }
}

/** Cliente HTTP con las cabeceras que Appwrite pide a una app Android. */
internal object Http {
    lateinit var client: OkHttpClient
        private set
    lateinit var cookies: PersistentCookieJar
        private set
    private lateinit var origin: String

    fun init(context: Context) {
        if (::client.isInitialized) return
        cookies = PersistentCookieJar(context.getSharedPreferences("lockedin-appwrite", Context.MODE_PRIVATE))
        origin = "appwrite-android://${context.packageName}"
        client = OkHttpClient.Builder()
            .cookieJar(cookies)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun request(path: String): Request.Builder = Request.Builder()
        .url(AppwriteConfig.endpoint + path)
        .header("X-Appwrite-Project", AppwriteConfig.project)
        .header("Origin", origin)
        .header("Content-Type", "application/json")

    private val JSON = "application/json".toMediaType()

    fun body(json: JSONObject): RequestBody = json.toString().toRequestBody(JSON)

    /** Ejecuta la petición en un hilo de red y regresa el JSON de respuesta. */
    suspend fun call(builder: Request.Builder): JSONObject = withContext(Dispatchers.IO) { callBlocking(builder) }

    fun callBlocking(builder: Request.Builder): JSONObject {
        val response = try {
            client.newCall(builder.build()).execute()
        } catch (e: IOException) {
            throw NetworkError(e.message ?: "Sin conexión")
        }
        response.use { r ->
            val text = r.body?.string().orEmpty()
            val json = if (text.isBlank()) JSONObject() else runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (!r.isSuccessful) {
                throw AppwriteError(json.optString("message", "Error ${r.code}"), json.optInt("code", r.code), json.optString("type"))
            }
            return json
        }
    }

    suspend fun get(path: String) = call(request(path).get())
    suspend fun post(path: String, json: JSONObject) = call(request(path).post(body(json)))
    suspend fun patch(path: String, json: JSONObject) = call(request(path).patch(body(json)))
    suspend fun put(path: String, json: JSONObject) = call(request(path).put(body(json)))
    suspend fun delete(path: String) = call(request(path).delete())

    fun getBlocking(path: String) = callBlocking(request(path).get())

    /** Sube un archivo (multipart) al bucket. */
    suspend fun upload(bucket: String, fileId: String, name: String, bytes: ByteArray, permissions: List<String>): JSONObject {
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("fileId", fileId)
            .addFormDataPart("file", name, bytes.toRequestBody("image/jpeg".toMediaType()))
        permissions.forEach { form.addFormDataPart("permissions[]", it) }
        val builder = Request.Builder()
            .url("${AppwriteConfig.endpoint}/storage/buckets/$bucket/files")
            .header("X-Appwrite-Project", AppwriteConfig.project)
            .header("Origin", origin)
            .post(form.build())
        return call(builder)
    }
}

class NetworkError(message: String) : Exception(message)

/** Permisos y roles de Appwrite. */
internal object Perm {
    fun read(role: String) = "read(\"$role\")"
    fun update(role: String) = "update(\"$role\")"
    fun delete(role: String) = "delete(\"$role\")"
    fun user(id: String) = "user:$id"
    const val USERS = "users"
    const val ANY = "any"

    /** Dueño: leer, cambiar y borrar. */
    fun owner(uid: String) = listOf(read(user(uid)), update(user(uid)), delete(user(uid)))
}

/** Consultas de Appwrite en su formato JSON. */
internal object AQuery {
    private fun q(method: String, attribute: String? = null, values: List<Any?>? = null): String = JSONObject().apply {
        put("method", method)
        if (attribute != null) put("attribute", attribute)
        if (values != null) put("values", JSONArray(values))
    }.toString()

    fun equal(attribute: String, value: Any?) = q("equal", attribute, listOf(value))
    fun contains(attribute: String, value: Any?) = q("contains", attribute, listOf(value))
    fun orderAsc(attribute: String) = q("orderAsc", attribute)
    fun orderDesc(attribute: String) = q("orderDesc", attribute)
    fun limit(n: Int) = q("limit", null, listOf(n))
}

/** ID válido para Appwrite (máx. 36, sin caracteres raros) a partir de una ruta. */
internal fun hashId(source: String): String =
    MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(32)

private val VALID_ID = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,35}$")

internal fun isValidId(id: String) = VALID_ID.matches(id)

internal fun encodePath(segment: String): String = java.net.URLEncoder.encode(segment, "UTF-8")
