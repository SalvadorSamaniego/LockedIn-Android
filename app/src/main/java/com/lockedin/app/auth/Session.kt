package com.lockedin.app.auth

import com.lockedin.app.db.remote.FirebaseNetworkException
import com.lockedin.app.db.remote.FirebaseTooManyRequestsException
import com.lockedin.app.db.remote.FirebaseAuthException
import com.lockedin.app.db.remote.FirebaseUser
import com.lockedin.app.db.remote.UserProfileChangeRequest
import com.lockedin.app.db.remote.FirebaseFirestoreException
import com.lockedin.app.db.remote.ListenerRegistration
import com.lockedin.app.db.Db
import com.lockedin.app.models.Actor
import com.lockedin.app.models.UserProfile
import com.lockedin.app.models.Users
import com.lockedin.app.models.mapUserProfile
import com.lockedin.app.models.toPublicProfileData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Estado de la sesión que toda la app observa (antes: el value de AuthContext). */
data class SessionState(
    val user: FirebaseUser? = null,
    val profile: UserProfile? = null,
    val loading: Boolean = true,
    val following: List<String> = emptyList(),
    /** UIDs que bloqueé: su contenido se oculta en toda la app. */
    val blocked: List<String> = emptyList(),
    val unreadNotifications: Int = 0,
) {
    /** Nombre y foto con los que actúo (likes, retos, notificaciones). */
    val actor: Actor?
        get() = user?.let { u ->
            Actor(
                uid = u.uid,
                name = profile?.nombre?.ifBlank { null } ?: u.displayName?.ifBlank { null }
                    ?: u.email?.substringBefore('@') ?: "Usuario",
                photoURL = profile?.photoURL.orEmpty(),
            )
        }
    val uid: String? get() = user?.uid
}

/**
 * Sesión global, como auth/session.go en Avante: escucha Firebase Auth y, con sesión,
 * el perfil, a quién sigo, a quién bloqueé y las notificaciones sin leer.
 */
object Session {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()
    val current: SessionState get() = _state.value

    private var listeners: List<ListenerRegistration> = emptyList()
    private var listeningUid: String? = null
    private var lastPublished = ""
    private var started = false

    fun start() {
        if (started) return
        started = true
        Db.auth.addAuthStateListener { auth -> onAuthChanged(auth.currentUser) }
    }

    private fun onAuthChanged(user: FirebaseUser?) {
        if (user?.uid == listeningUid && user != null) {
            _state.update { it.copy(user = user) }
            return
        }
        listeners.forEach { it.remove() }
        listeners = emptyList()
        listeningUid = user?.uid
        lastPublished = ""
        _state.value = SessionState(user = user, loading = user != null)
        if (user == null) return

        val uid = user.uid
        listeners = listOf(
            Db.user(uid).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _state.update { it.copy(loading = false) }
                    return@addSnapshotListener
                }
                val profile = snapshot?.takeIf { it.exists() }?.data?.let(::mapUserProfile)
                _state.update { it.copy(profile = profile, loading = false) }
                // Mantiene al día la copia pública del perfil; solo escribe si algo cambió.
                if (profile != null) {
                    val serialized = toPublicProfileData(profile).toString()
                    if (serialized != lastPublished) {
                        lastPublished = serialized
                        scope.launch {
                            runCatching { Users.publishPublicProfile(uid, profile) }.onFailure { lastPublished = "" }
                        }
                    }
                }
            },
            Db.userCol(uid, "following").addSnapshotListener { snapshot, _ ->
                _state.update { it.copy(following = snapshot?.documents?.map { d -> d.id }.orEmpty()) }
            },
            Db.userCol(uid, "blocked").addSnapshotListener { snapshot, _ ->
                _state.update { it.copy(blocked = snapshot?.documents?.map { d -> d.id }.orEmpty()) }
            },
            Db.userCol(uid, "notifications").whereEqualTo("read", false).addSnapshotListener { snapshot, _ ->
                _state.update { it.copy(unreadNotifications = snapshot?.size() ?: 0) }
            },
        )
    }

    fun requireUser(message: String = "Debes iniciar sesión."): FirebaseUser =
        _state.value.user ?: throw IllegalStateException(message)

    fun requireActor(message: String = "Debes iniciar sesión."): Actor =
        _state.value.actor ?: throw IllegalStateException(message)

    suspend fun login(email: String, password: String) {
        Db.auth.signInWithEmailAndPassword(email.trim().lowercase(), password).await()
    }

    suspend fun register(name: String, email: String, password: String) {
        val credential = Db.auth.createUserWithEmailAndPassword(email.trim().lowercase(), password).await()
        val user = credential.user ?: throw IllegalStateException("No se pudo crear la cuenta.")
        val normalizedName = name.trim()
        try {
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(normalizedName).build()).await()
            Users.createProfile(user.uid, normalizedName, user.email)
        } catch (e: Exception) {
            runCatching { user.delete().await() }
            throw e
        }
    }

    fun logout() {
        Db.auth.signOut()
    }
}

/** Mensaje en español para errores de acceso (mismos textos que la versión Expo). */
fun authErrorMessage(error: Throwable): String = when (error) {
    is FirebaseTooManyRequestsException -> "Demasiados intentos. Espera un momento."
    is FirebaseNetworkException -> "Revisa tu conexión e inténtalo de nuevo."
    is FirebaseFirestoreException ->
        if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) "No se pudo guardar tu perfil. Revisa las reglas de Firestore."
        else "No se pudo completar el acceso. Inténtalo de nuevo."
    is FirebaseAuthException -> when (error.errorCode) {
        "ERROR_EMAIL_ALREADY_IN_USE" -> "Ese email ya tiene una cuenta."
        "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD" -> "Email o contraseña incorrectos."
        "ERROR_INVALID_EMAIL" -> "Escribe un email válido."
        "ERROR_USER_DISABLED" -> "Esta cuenta está desactivada."
        "ERROR_USER_NOT_FOUND" -> "No encontramos una cuenta con ese email."
        "ERROR_WEAK_PASSWORD" -> "La contraseña debe tener al menos 8 caracteres."
        "ERROR_TOO_MANY_REQUESTS" -> "Demasiados intentos. Espera un momento."
        else -> "No se pudo completar el acceso. Inténtalo de nuevo."
    }
    else -> "No se pudo completar el acceso. Inténtalo de nuevo."
}

/** true si el error es de contraseña incorrecta (para eliminar la cuenta). */
fun isWrongPassword(error: Throwable): Boolean =
    error is FirebaseAuthException && error.errorCode in setOf("ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL")
