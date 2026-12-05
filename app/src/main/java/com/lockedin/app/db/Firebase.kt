package com.lockedin.app.db

import android.content.Context
import com.lockedin.app.db.local.CollectionReference
import com.lockedin.app.db.local.DocumentReference
import com.lockedin.app.db.local.DocumentSnapshot
import com.lockedin.app.db.local.FirebaseAuth
import com.lockedin.app.db.local.FirebaseFirestore
import com.lockedin.app.db.local.Query
import com.lockedin.app.db.local.QuerySnapshot
import com.lockedin.app.db.local.Timestamp
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Conexión global a los datos, igual que db.DB en Avante: se inicializa una vez con
 * [connect] desde LockedInApp y el resto de la app usa Db.auth / Db.firestore.
 *
 * POR AHORA TODO ES LOCAL: cuentas, documentos y fotos se guardan en el teléfono
 * (ver db/local). Las clases imitan a las de Firebase, así que para volver a Firebase
 * solo se regresan los imports y este connect().
 */
object Db {
    lateinit var context: Context
        private set
    lateinit var auth: FirebaseAuth
        private set
    lateinit var firestore: FirebaseFirestore
        private set

    /** Motivo por el que no se pudo abrir la base local (null = lista). */
    var configError: String? = null
        private set

    fun connect(context: Context): Boolean = try {
        this.context = context.applicationContext
        auth = FirebaseAuth.getInstance(this.context)
        firestore = FirebaseFirestore.getInstance(this.context)
        configError = null
        true
    } catch (e: Exception) {
        configError = "No se pudo abrir la base de datos local: ${e.message}"
        false
    }

    // Atajos de colecciones (mismas rutas que en firestore.rules).
    fun users(): CollectionReference = firestore.collection("users")
    fun user(uid: String): DocumentReference = users().document(uid)
    fun userCol(uid: String, name: String): CollectionReference = user(uid).collection(name)
    fun profiles(): CollectionReference = firestore.collection("profiles")
    fun posts(): CollectionReference = firestore.collection("posts")
    fun challenges(): CollectionReference = firestore.collection("challenges")
    fun reports(): CollectionReference = firestore.collection("reports")
}

/** Escucha una consulta en tiempo real (onSnapshot) como Flow. */
fun Query.listen(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

/** Escucha un documento en tiempo real (onSnapshot) como Flow. */
fun DocumentReference.listen(): Flow<DocumentSnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

/**
 * Datos del documento. Los serverTimestamp() pendientes se leen con la hora estimada,
 * igual que el `?? Date.now()` de la versión Expo.
 */
fun DocumentSnapshot.fields(): Map<String, Any?> =
    getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: emptyMap()

fun Map<String, Any?>.str(key: String, default: String = ""): String =
    when (val value = this[key]) {
        null -> default
        is String -> value
        else -> value.toString()
    }

fun Map<String, Any?>.int(key: String, default: Int = 0): Int =
    when (val value = this[key]) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: default
        else -> default
    }

fun Map<String, Any?>.bool(key: String): Boolean = this[key] == true

fun Map<String, Any?>.millis(key: String): Long? = (this[key] as? Timestamp)?.toDate()?.time

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.strings(key: String): List<String> =
    (this[key] as? List<Any?>)?.mapNotNull { it as? String } ?: emptyList()

@Suppress("UNCHECKED_CAST")
fun Map<String, Any?>.map(key: String): Map<String, Any?> = (this[key] as? Map<String, Any?>) ?: emptyMap()
