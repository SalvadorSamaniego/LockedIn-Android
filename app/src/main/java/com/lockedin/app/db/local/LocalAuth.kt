package com.lockedin.app.db.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/*
 * Cuentas LOCALES con la misma forma que FirebaseAuth (correo y contraseña).
 * Las cuentas se guardan en SharedPreferences del teléfono; la contraseña se guarda como
 * hash SHA-256 con sal, nunca en texto plano. Solo sirven en este dispositivo.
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

    fun updateProfile(request: UserProfileChangeRequest): Task<Unit> = Task.of {
        displayName = request.displayName
        auth.saveName(uid, request.displayName)
    }

    fun reauthenticate(credential: AuthCredential): Task<Unit> = Task.of { auth.checkPassword(credential.email, credential.password) }

    fun delete(): Task<Unit> = Task.of { auth.deleteAccount(uid) }
}

class FirebaseAuth private constructor(private val prefs: SharedPreferences) {
    fun interface AuthStateListener {
        fun onAuthStateChanged(auth: FirebaseAuth)
    }

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<AuthStateListener>()

    var currentUser: FirebaseUser? = loadSession()
        private set

    fun addAuthStateListener(listener: AuthStateListener) {
        listeners += listener
        main.post { listener.onAuthStateChanged(this) }
    }

    fun removeAuthStateListener(listener: AuthStateListener) {
        listeners -= listener
    }

    fun signInWithEmailAndPassword(email: String, password: String): Task<AuthResult> = Task.of {
        val account = checkPassword(email, password)
        setCurrent(FirebaseUser(this, account.getString("uid"), account.getString("email"), account.optString("name").ifEmpty { null }))
        AuthResult(currentUser)
    }

    fun createUserWithEmailAndPassword(email: String, password: String): Task<AuthResult> = Task.of {
        val key = email.trim().lowercase()
        if (!Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(key)) throw FirebaseAuthException("ERROR_INVALID_EMAIL", "Correo inválido.")
        if (password.length < 6) throw FirebaseAuthException("ERROR_WEAK_PASSWORD", "La contraseña es muy corta.")
        if (accounts().has(key)) throw FirebaseAuthException("ERROR_EMAIL_ALREADY_IN_USE", "El correo ya está registrado.")
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val uid = UUID.randomUUID().toString().replace("-", "").take(28)
        val account = JSONObject()
            .put("uid", uid)
            .put("email", key)
            .put("salt", salt)
            .put("hash", hash(salt, password))
            .put("name", "")
        saveAccounts(accounts().put(key, account))
        setCurrent(FirebaseUser(this, uid, key, null))
        AuthResult(currentUser)
    }

    fun signOut() = setCurrent(null)

    internal fun checkPassword(email: String, password: String): JSONObject {
        val key = email.trim().lowercase()
        val account = accounts().optJSONObject(key)
            ?: throw FirebaseAuthException("ERROR_USER_NOT_FOUND", "No existe una cuenta con ese correo.")
        if (hash(account.getString("salt"), password) != account.getString("hash")) {
            throw FirebaseAuthException("ERROR_WRONG_PASSWORD", "Contraseña incorrecta.")
        }
        return account
    }

    internal fun saveName(uid: String, name: String?) {
        val all = accounts()
        all.keys().forEach { key ->
            val account = all.getJSONObject(key)
            if (account.getString("uid") == uid) account.put("name", name.orEmpty())
        }
        saveAccounts(all)
    }

    internal fun deleteAccount(uid: String) {
        val all = accounts()
        all.keys().asSequence().toList().forEach { key -> if (all.getJSONObject(key).getString("uid") == uid) all.remove(key) }
        saveAccounts(all)
        if (currentUser?.uid == uid) setCurrent(null)
    }

    private fun setCurrent(user: FirebaseUser?) {
        currentUser = user
        prefs.edit().putString("session", user?.uid).apply()
        main.post { listeners.toList().forEach { it.onAuthStateChanged(this) } }
    }

    private fun loadSession(): FirebaseUser? {
        val uid = prefs.getString("session", null) ?: return null
        val all = accounts()
        all.keys().forEach { key ->
            val a = all.getJSONObject(key)
            if (a.getString("uid") == uid) return FirebaseUser(this, uid, a.getString("email"), a.optString("name").ifEmpty { null })
        }
        return null
    }

    private fun accounts(): JSONObject = JSONObject(prefs.getString("accounts", null) ?: "{}")
    private fun saveAccounts(all: JSONObject) = prefs.edit().putString("accounts", all.toString()).apply()

    private fun hash(salt: String, password: String): String =
        MessageDigest.getInstance("SHA-256").digest("$salt:$password".toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        @Volatile private var instance: FirebaseAuth? = null

        fun getInstance(context: Context): FirebaseAuth =
            instance ?: synchronized(this) {
                instance ?: FirebaseAuth(context.getSharedPreferences("lockedin-auth", Context.MODE_PRIVATE)).also { instance = it }
            }
    }
}
