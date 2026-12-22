package com.lockedin.app.db.remote

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/*
 * Cuentas en Appwrite (correo y contraseña) con la misma forma que FirebaseAuth.
 * El usuario de la última sesión se guarda en el teléfono para abrir la app al instante;
 * en segundo plano se confirma con Appwrite que la sesión siga viva.
 */

/** Mismos códigos de error que FirebaseAuth para que authErrorMessage() funcione igual. */
class FirebaseAuthException(val errorCode: String, message: String) : Exception(message)

class FirebaseNetworkException(message: String) : Exception(message)
class FirebaseTooManyRequestsException(message: String) : Exception(message)

class UserProfileChangeRequest private constructor(val displayName: String?) {
    class Builder {
        private var name: String? = null
        fun setDisplayName(name: String?): Builder = apply { this.name = name }
        fun build(): UserProfileChangeRequest = UserProfileChangeRequest(name)
    }
}

class AuthCredential internal constructor(val email: String, val password: String)

object EmailAuthProvider {
    fun getCredential(email: String, password: String): AuthCredential = AuthCredential(email, password)
}

class AuthResult internal constructor(val user: FirebaseUser?)

class FirebaseUser internal constructor(
    private val auth: FirebaseAuth,
    val uid: String,
    val email: String?,
    displayName: String?,
) {
    var displayName: String? = displayName
        private set
    val photoUrl: android.net.Uri? = null

    fun updateProfile(request: UserProfileChangeRequest): Task<Unit> = Task {
        authErrors { Http.patch("/account/name", JSONObject().put("name", request.displayName.orEmpty())) }
        displayName = request.displayName
        auth.remember(this)
    }

    /** Confirma la contraseña: Appwrite la valida al "cambiarla" por la misma. */
    fun reauthenticate(credential: AuthCredential): Task<Unit> = Task {
        authErrors {
            Http.patch("/account/password", JSONObject().put("password", credential.password).put("oldPassword", credential.password))
        }
    }

    /** Desactiva la cuenta (desde la app no se puede borrar del todo) y cierra la sesión. */
    fun delete(): Task<Unit> = Task {
        authErrors { Http.patch("/account/status", JSONObject()) }
        auth.clearSession()
    }
}

class FirebaseAuth private constructor(private val prefs: SharedPreferences) {
    fun interface AuthStateListener {
        fun onAuthStateChanged(auth: FirebaseAuth)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<AuthStateListener>()

    @Volatile
    var currentUser: FirebaseUser? = loadCached()
        private set

    init {
        // Confirma en segundo plano que la sesión guardada siga viva.
        if (currentUser != null) {
            taskScope.launch {
                try {
                    val account = Http.get("/account")
                    setCurrent(userFrom(account))
                } catch (e: AppwriteError) {
                    if (e.code == 401) clearSession()
                } catch (_: NetworkError) {
                    // Sin internet: se queda con la sesión guardada.
                }
            }
        }
    }

    fun addAuthStateListener(listener: AuthStateListener) {
        listeners += listener
        main.post { listener.onAuthStateChanged(this) }
    }

    fun removeAuthStateListener(listener: AuthStateListener) {
        listeners -= listener
    }

    fun signInWithEmailAndPassword(email: String, password: String): Task<AuthResult> = Task {
        authErrors {
            try {
                Http.post("/account/sessions/email", JSONObject().put("email", email).put("password", password))
            } catch (e: AppwriteError) {
                // Ya había una sesión abierta en este teléfono: se cierra y se vuelve a intentar.
                if (e.type != "user_session_already_exists") throw e
                runCatching { Http.delete("/account/sessions/current") }
                Http.cookies.clear()
                Http.post("/account/sessions/email", JSONObject().put("email", email).put("password", password))
            }
            setCurrent(userFrom(Http.get("/account")))
        }
        RealtimeSocket.restart()
        Hub.refreshAll()
        AuthResult(currentUser)
    }

    fun createUserWithEmailAndPassword(email: String, password: String): Task<AuthResult> = Task {
        authErrors {
            if (password.length < 8) throw FirebaseAuthException("ERROR_WEAK_PASSWORD", "La contraseña es muy corta.")
            // Appwrite solo deja crear cuentas sin sesión abierta.
            runCatching { Http.delete("/account/sessions/current") }
            Http.cookies.clear()
            val userId = UUID.randomUUID().toString().replace("-", "").take(20)
            Http.post("/account", JSONObject().put("userId", userId).put("email", email).put("password", password))
            Http.post("/account/sessions/email", JSONObject().put("email", email).put("password", password))
            setCurrent(userFrom(Http.get("/account")))
        }
        RealtimeSocket.restart()
        AuthResult(currentUser)
    }

    fun signOut() {
        taskScope.launch {
            runCatching { Http.delete("/account/sessions/current") }
            Http.cookies.clear()
            RealtimeSocket.restart()
        }
        setCurrent(null)
    }

    internal fun clearSession() {
        Http.cookies.clear()
        setCurrent(null)
        RealtimeSocket.restart()
    }

    internal fun remember(user: FirebaseUser) {
        prefs.edit().putString("uid", user.uid).putString("email", user.email).putString("name", user.displayName).apply()
    }

    private fun setCurrent(user: FirebaseUser?) {
        val changed = user?.uid != currentUser?.uid || user?.displayName != currentUser?.displayName
        currentUser = user
        if (user != null) remember(user) else prefs.edit().clear().apply()
        if (changed) main.post { listeners.toList().forEach { it.onAuthStateChanged(this) } }
    }

    private fun userFrom(account: JSONObject) = FirebaseUser(
        this,
        account.getString("\$id"),
        account.optString("email").ifEmpty { null },
        account.optString("name").ifEmpty { null },
    )

    private fun loadCached(): FirebaseUser? {
        val uid = prefs.getString("uid", null) ?: return null
        return FirebaseUser(this, uid, prefs.getString("email", null), prefs.getString("name", null))
    }

    companion object {
        @Volatile private var instance: FirebaseAuth? = null

        fun getInstance(context: Context): FirebaseAuth =
            instance ?: synchronized(this) {
                Http.init(context)
                instance ?: FirebaseAuth(context.getSharedPreferences("lockedin-auth", Context.MODE_PRIVATE)).also { instance = it }
            }

        /** UID de la sesión actual (para permisos de filas nuevas). */
        internal fun cachedUid(): String? = instance?.currentUser?.uid
    }
}

/** Errores de Appwrite → los mismos códigos que FirebaseAuth. */
private suspend fun <T> authErrors(block: suspend () -> T): T = try {
    block()
} catch (e: NetworkError) {
    throw FirebaseNetworkException("Sin conexión")
} catch (e: AppwriteError) {
    if (e.code == 429) throw FirebaseTooManyRequestsException("Demasiados intentos")
    val message = e.message.orEmpty().lowercase()
    val code = when {
        e.type == "user_invalid_credentials" || e.type == "user_password_mismatch" -> "ERROR_WRONG_PASSWORD"
        e.type == "user_already_exists" || e.type == "user_email_already_exists" -> "ERROR_EMAIL_ALREADY_IN_USE"
        e.type == "user_blocked" -> "ERROR_USER_DISABLED"
        e.type == "user_not_found" -> "ERROR_USER_NOT_FOUND"
        "email" in message -> "ERROR_INVALID_EMAIL"
        "password" in message -> "ERROR_WEAK_PASSWORD"
        else -> "ERROR_UNKNOWN"
    }
    throw FirebaseAuthException(code, e.message ?: "Error de Appwrite")
}
