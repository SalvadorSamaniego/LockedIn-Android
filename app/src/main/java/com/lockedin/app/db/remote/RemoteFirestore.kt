package com.lockedin.app.db.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/*
 * API con la misma forma que Firestore (colecciones, documentos, consultas, listeners, lotes y
 * transacciones), guardando en Appwrite. Los models no cambian: solo importan estas clases.
 *
 * Diferencias con Firestore:
 *  - Los lotes y transacciones se aplican en orden, no de forma atómica.
 *  - likes, comments y participantCount los cuenta la función `contadores` en el servidor.
 *  - createdAt es la fecha de creación de la fila ($createdAt).
 */

internal val taskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val mainHandler = Handler(Looper.getMainLooper())

// --- Tipos de valor -----------------------------------------------------------------------

/** Fecha guardada (equivale a com.google.firebase.Timestamp). */
class Timestamp(val millis: Long) : Comparable<Timestamp> {
    constructor(date: Date) : this(date.time)

    fun toDate(): Date = Date(millis)
    override fun compareTo(other: Timestamp): Int = millis.compareTo(other.millis)
    override fun equals(other: Any?): Boolean = other is Timestamp && other.millis == millis
    override fun hashCode(): Int = millis.hashCode()

    companion object {
        fun now(): Timestamp = Timestamp(System.currentTimeMillis())
    }
}

/** Valores especiales al escribir (serverTimestamp, increment, arrayUnion, arrayRemove, delete). */
sealed class FieldValue {
    internal object ServerTimestamp : FieldValue()
    internal object Delete : FieldValue()
    internal class Increment(val by: Number) : FieldValue()
    internal class ArrayUnion(val items: List<Any?>) : FieldValue()
    internal class ArrayRemove(val items: List<Any?>) : FieldValue()

    companion object {
        fun serverTimestamp(): FieldValue = ServerTimestamp
        fun delete(): FieldValue = Delete
        fun increment(by: Long): FieldValue = Increment(by)
        fun increment(by: Double): FieldValue = Increment(by)
        fun arrayUnion(vararg items: Any?): FieldValue = ArrayUnion(items.toList())
        fun arrayRemove(vararg items: Any?): FieldValue = ArrayRemove(items.toList())
    }
}

class SetOptions private constructor(val merge: Boolean) {
    companion object {
        fun merge(): SetOptions = SetOptions(true)
    }
}

enum class AggregateSource { SERVER }

class FirebaseFirestoreException(message: String, val code: Code) : Exception(message) {
    enum class Code { NOT_FOUND, PERMISSION_DENIED, ABORTED, UNAVAILABLE, UNKNOWN }
}

fun interface ListenerRegistration {
    fun remove()
}

/** Operación en curso: empieza al crearse (como Firebase) y await() espera su resultado. */
class Task<T> internal constructor(block: suspend () -> T) {
    private val deferred = taskScope.async { translateErrors { block() } }

    suspend fun await(): T = deferred.await()
}

/** Convierte errores de Appwrite y de red a los tipos que ya maneja la app. */
internal suspend fun <T> translateErrors(block: suspend () -> T): T = try {
    block()
} catch (e: AppwriteError) {
    val code = when (e.code) {
        404 -> FirebaseFirestoreException.Code.NOT_FOUND
        401, 403 -> FirebaseFirestoreException.Code.PERMISSION_DENIED
        409 -> FirebaseFirestoreException.Code.ABORTED
        else -> FirebaseFirestoreException.Code.UNKNOWN
    }
    throw FirebaseFirestoreException(e.message ?: "Error de Appwrite", code)
} catch (e: NetworkError) {
    throw FirebaseFirestoreException("Revisa tu conexión e inténtalo de nuevo.", FirebaseFirestoreException.Code.UNAVAILABLE)
}

// --- Conversión de valores ----------------------------------------------------------------

private fun normalize(v: Any?): Any? = when (v) {
    is Int -> v.toLong()
    is Short -> v.toLong()
    is Byte -> v.toLong()
    is Float -> v.toDouble()
    is Map<*, *> -> v.entries.associateTo(LinkedHashMap()) { (k, x) -> k.toString() to normalize(x) }
    is Array<*> -> v.map { normalize(it) }
    is List<*> -> v.map { normalize(it) }
    is Date -> Timestamp(v)
    else -> v
}

private fun resolve(current: Any?, value: Any?): Any? = when (value) {
    is FieldValue.ServerTimestamp -> Timestamp.now()
    is FieldValue.Increment -> {
        val base = current as? Number ?: 0L
        if (value.by is Double || base is Double) base.toDouble() + value.by.toDouble() else base.toLong() + value.by.toLong()
    }
    is FieldValue.ArrayUnion -> {
        val list = (current as? List<*>)?.toMutableList() ?: mutableListOf()
        value.items.map(::normalize).forEach { if (it !in list) list += it }
        list
    }
    is FieldValue.ArrayRemove -> {
        val remove = value.items.map(::normalize)
        (current as? List<*>)?.filter { it !in remove } ?: emptyList<Any?>()
    }
    is Map<*, *> -> value.entries.associateTo(LinkedHashMap()) { (k, x) -> k.toString() to resolve((current as? Map<*, *>)?.get(k), x) }
    else -> normalize(value)
}

@Suppress("UNCHECKED_CAST")
private fun applyFields(target: MutableMap<String, Any?>, fields: Map<String, Any?>, dotted: Boolean) {
    fields.forEach { (key, value) ->
        val parts = if (dotted) key.split('.') else listOf(key)
        var node = target
        parts.dropLast(1).forEach { part ->
            val next = (node[part] as? Map<String, Any?>)?.toMutableMap() ?: LinkedHashMap()
            node[part] = next
            node = next
        }
        val leaf = parts.last()
        if (value is FieldValue.Delete) node.remove(leaf) else node[leaf] = resolve(node[leaf], value)
    }
}

@Suppress("UNCHECKED_CAST")
private fun mergeInto(target: MutableMap<String, Any?>, data: Map<String, Any?>) {
    data.forEach { (k, v) ->
        val existing = target[k]
        if (v is Map<*, *> && existing is Map<*, *>) {
            val copy = (existing as Map<String, Any?>).toMutableMap()
            mergeInto(copy, v as Map<String, Any?>)
            target[k] = copy
        } else if (v is FieldValue.Delete) {
            target.remove(k)
        } else {
            target[k] = resolve(existing, v)
        }
    }
}

private fun pairsToMap(field: String, value: Any?, more: Array<out Any?>): Map<String, Any?> {
    val map = linkedMapOf(field to value)
    more.toList().chunked(2).forEach { (k, v) -> map[k as String] = v }
    return map
}

internal object Json {
    fun toValue(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> v.keys().asSequence().associateWithTo(LinkedHashMap()) { toValue(v.opt(it)) }
        is JSONArray -> (0 until v.length()).map { toValue(v.opt(it)) }
        is Int -> v.toLong()
        is Float -> v.toDouble()
        else -> v
    }

    fun fromValue(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Timestamp -> v.millis
        is Map<*, *> -> JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), fromValue(x)) } }
        is List<*> -> JSONArray().apply { v.forEach { put(fromValue(it)) } }
        else -> v
    }
}

/** Fila de Appwrite ↔ datos estilo Firestore. */
internal object Codec {
    /** Fila → mapa que leen los models. */
    fun decode(spec: TableSpec, row: JSONObject): MutableMap<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        row.keys().forEach { key ->
            if (key.startsWith("$")) return@forEach
            val raw = row.opt(key)
            out[key] = if (key in spec.json && raw is String) {
                runCatching { Json.toValue(if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONObject(raw)) }.getOrNull()
            } else {
                Json.toValue(raw)
            }
        }
        if (spec === Specs.users) {
            out["enfoque"] = linkedMapOf("sesiones" to (out.remove("enfoqueSesiones") ?: 0L), "minutos" to (out.remove("enfoqueMinutos") ?: 0L))
        }
        out["createdAt"] = createdAt(row)
        if (spec === Specs.participants) out["joinedAt"] = out["createdAt"]
        return out
    }

    fun createdAt(row: JSONObject): Timestamp =
        runCatching { Timestamp(OffsetDateTime.parse(row.optString("\$createdAt")).toInstant().toEpochMilli()) }.getOrElse { Timestamp.now() }

    /** Mapa de la app → columnas de la tabla (descarta lo que no tiene columna, como createdAt). */
    fun encode(spec: TableSpec, data: Map<String, Any?>): LinkedHashMap<String, Any?> {
        val source = LinkedHashMap(data)
        if (spec === Specs.users) {
            (source.remove("enfoque") as? Map<*, *>)?.let {
                source["enfoqueSesiones"] = (it["sesiones"] as? Number)?.toLong() ?: 0L
                source["enfoqueMinutos"] = (it["minutos"] as? Number)?.toLong() ?: 0L
            }
        }
        val out = LinkedHashMap<String, Any?>()
        source.forEach { (key, value) ->
            if (key !in spec.columns) return@forEach
            out[key] = when {
                value == null -> null
                key in spec.json -> Json.fromValue(value).toString()
                value is Timestamp -> null
                else -> value
            }
        }
        return out
    }
}

// --- Filas en Appwrite -------------------------------------------------------------------

internal object Rows {
    private fun base(table: String) = "/tablesdb/${AppwriteConfig.DATABASE}/tables/$table/rows"

    suspend fun get(target: DocTarget): JSONObject? = try {
        Http.get("${base(target.spec.name)}/${encodePath(target.rowId)}")
    } catch (e: AppwriteError) {
        if (e.code == 404) null else throw e
    }

    fun getBlocking(target: DocTarget): JSONObject? = try {
        Http.getBlocking("${base(target.spec.name)}/${encodePath(target.rowId)}")
    } catch (e: AppwriteError) {
        if (e.code == 404) null else throw e
    }

    suspend fun list(table: String, queries: List<String>): JSONObject {
        val params = queries.joinToString("&") { "queries[]=${encodePath(it)}" }
        return Http.get(base(table) + if (params.isEmpty()) "" else "?$params")
    }

    private fun toJson(columns: Map<String, Any?>): JSONObject =
        JSONObject().apply { columns.forEach { (k, v) -> put(k, Json.fromValue(v)) } }

    suspend fun create(target: DocTarget, columns: Map<String, Any?>, permissions: List<String>) {
        Http.post(
            base(target.spec.name),
            JSONObject().put("rowId", target.rowId).put("data", toJson(columns)).put("permissions", JSONArray(permissions)),
        )
    }

    suspend fun update(target: DocTarget, columns: Map<String, Any?>) {
        if (columns.isEmpty()) return
        Http.patch("${base(target.spec.name)}/${encodePath(target.rowId)}", JSONObject().put("data", toJson(columns)))
    }

    suspend fun delete(target: DocTarget) {
        try {
            Http.delete("${base(target.spec.name)}/${encodePath(target.rowId)}")
        } catch (e: AppwriteError) {
            if (e.code != 404) throw e
        }
    }
}

/** Escrituras estilo Firestore sobre filas de Appwrite. */
internal object Writes {
    private fun me(): String? = runCatching { FirebaseAuth.cachedUid() }.getOrNull()

    suspend fun set(path: String, data: Map<String, Any?>, options: SetOptions?) {
        val target = Paths.doc(path)
        val existing = Rows.get(target)
        if (existing != null) {
            val before = Codec.decode(target.spec, existing)
            val after = if (options?.merge == true) before.toMutableMap().also { mergeInto(it, data) }
            else before.toMutableMap().also { applyFields(it, data, dotted = false) }
            writeDiff(target, before, after, keepCounters = false)
        } else {
            val fresh = LinkedHashMap<String, Any?>()
            applyFields(fresh, data, dotted = false)
            val columns = Codec.encode(target.spec, fresh)
            columns.putAll(target.fixed.filterKeys { it in target.spec.columns })
            try {
                Rows.create(target, columns, Paths.permissions(target, columns, me()))
            } catch (e: AppwriteError) {
                // Otra escritura la creó primero: se actualiza.
                if (e.code != 409) throw e
                Rows.update(target, columns.filterKeys { it !in target.spec.counters })
            }
        }
        Hub.changed(target.spec.name)
    }

    suspend fun update(path: String, fields: Map<String, Any?>) {
        val target = Paths.doc(path)
        val existing = Rows.get(target)
            ?: throw FirebaseFirestoreException("No existe el documento $path", FirebaseFirestoreException.Code.NOT_FOUND)
        val before = Codec.decode(target.spec, existing)
        val after = before.toMutableMap()
        applyFields(after, fields, dotted = true)
        writeDiff(target, before, after, keepCounters = false)
        Hub.changed(target.spec.name)
    }

    suspend fun delete(path: String) {
        val target = Paths.doc(path)
        Rows.delete(target)
        Hub.changed(target.spec.name)
    }

    /** Solo manda las columnas que cambiaron (los contadores los cuenta el servidor). */
    private suspend fun writeDiff(target: DocTarget, before: Map<String, Any?>, after: Map<String, Any?>, keepCounters: Boolean) {
        val old = Codec.encode(target.spec, before)
        val new = Codec.encode(target.spec, after)
        val changed = LinkedHashMap<String, Any?>()
        target.spec.columns.forEach { col ->
            if (!keepCounters && col in target.spec.counters) return@forEach
            val inNew = new.containsKey(col)
            val inOld = old.containsKey(col)
            if (inNew && new[col] != old[col]) changed[col] = new[col]
            if (!inNew && inOld && old[col] != null) changed[col] = null
        }
        Rows.update(target, changed)
    }
}

// --- Escuchas en tiempo real --------------------------------------------------------------

/** Quién escucha cada tabla; cualquier cambio (local o por Realtime) vuelve a consultar. */
internal object Hub {
    private val listeners = ConcurrentHashMap<String, MutableSet<() -> Unit>>()

    fun register(table: String, refresh: () -> Unit): ListenerRegistration {
        listeners.getOrPut(table) { ConcurrentHashMap.newKeySet() }.add(refresh)
        RealtimeSocket.watch(table)
        refresh()
        return ListenerRegistration { listeners[table]?.remove(refresh) }
    }

    fun changed(table: String) {
        listeners[table]?.toList()?.forEach { it() }
    }

    /** Tras iniciar o cerrar sesión: todo vuelve a consultarse con los permisos nuevos. */
    fun refreshAll() {
        listeners.values.flatten().forEach { it() }
    }
}

/** Corre la consulta poco después del último cambio (varios eventos seguidos = una consulta). */
private class Debounced(private val run: suspend () -> Unit) {
    private var job: Job? = null

    @Synchronized
    fun trigger() {
        job?.cancel()
        job = taskScope.launch {
            delay(150)
            runCatching { run() }
        }
    }
}

// --- API estilo Firestore ---------------------------------------------------------------------

class FirebaseFirestore internal constructor() {
    fun collection(path: String): CollectionReference = CollectionReference(path)
    fun batch(): WriteBatch = WriteBatch()

    /** Las lecturas de la transacción van a la red al momento; las escrituras se aplican al final. */
    fun <T> runTransaction(block: (Transaction) -> T): Task<T> = Task {
        val tx = Transaction()
        val result = block(tx)
        tx.commit()
        result
    }

    companion object {
        private val instance = FirebaseFirestore()

        fun getInstance(context: Context): FirebaseFirestore {
            Http.init(context)
            return instance
        }
    }
}

class DocumentSnapshot internal constructor(
    val id: String,
    val reference: DocumentReference,
    private val fields: Map<String, Any?>?,
) {
    enum class ServerTimestampBehavior { ESTIMATE, NONE, PREVIOUS }

    fun exists(): Boolean = fields != null
    val data: Map<String, Any?>? get() = fields
    fun getData(@Suppress("UNUSED_PARAMETER") behavior: ServerTimestampBehavior): Map<String, Any?>? = fields

    fun get(field: String): Any? {
        var node: Any? = fields
        field.split('.').forEach { node = (node as? Map<*, *>)?.get(it) }
        return node
    }

    fun getString(field: String): String? = get(field) as? String
    fun getBoolean(field: String): Boolean? = get(field) as? Boolean
    fun getLong(field: String): Long? = (get(field) as? Number)?.toLong()
    fun getDouble(field: String): Double? = (get(field) as? Number)?.toDouble()
    fun getTimestamp(field: String): Timestamp? = get(field) as? Timestamp
}

class QuerySnapshot internal constructor(val documents: List<DocumentSnapshot>) : Iterable<DocumentSnapshot> {
    val isEmpty: Boolean get() = documents.isEmpty()
    fun size(): Int = documents.size
    override fun iterator(): Iterator<DocumentSnapshot> = documents.iterator()
}

class AggregateQuerySnapshot internal constructor(val count: Long)

class AggregateQuery internal constructor(private val query: Query) {
    fun get(@Suppress("UNUSED_PARAMETER") source: AggregateSource): Task<AggregateQuerySnapshot> =
        Task { AggregateQuerySnapshot(query.countRows()) }
}

internal sealed class Filter {
    class Equal(val field: String, val value: Any?) : Filter()
    class ArrayContains(val field: String, val value: Any?) : Filter()
}

open class Query internal constructor(
    internal val path: String,
    private val filters: List<Filter> = emptyList(),
    private val orders: List<Pair<String, Direction>> = emptyList(),
    private val max: Long? = null,
) {
    enum class Direction { ASCENDING, DESCENDING }

    fun whereEqualTo(field: String, value: Any?): Query = Query(path, filters + Filter.Equal(field, value), orders, max)
    fun whereArrayContains(field: String, value: Any): Query = Query(path, filters + Filter.ArrayContains(field, value), orders, max)
    fun orderBy(field: String, direction: Direction = Direction.ASCENDING): Query = Query(path, filters, orders + (field to direction), max)
    fun limit(n: Long): Query = Query(path, filters, orders, n)
    fun count(): AggregateQuery = AggregateQuery(this)

    private fun column(field: String) = if (field == "createdAt" || field == "joinedAt") "\$createdAt" else field

    private fun queries(limit: Int): List<String> {
        val target = Paths.collection(path)
        val list = mutableListOf<String>()
        target.filters.forEach { (k, v) -> list += AQuery.equal(k, v) }
        filters.forEach { f ->
            when (f) {
                is Filter.Equal -> list += AQuery.equal(column(f.field), normalize(f.value))
                is Filter.ArrayContains -> list += AQuery.contains(column(f.field), normalize(f.value))
            }
        }
        orders.forEach { (field, dir) -> list += if (dir == Direction.DESCENDING) AQuery.orderDesc(column(field)) else AQuery.orderAsc(column(field)) }
        list += AQuery.limit(limit)
        return list
    }

    internal suspend fun run(): List<DocumentSnapshot> {
        val target = Paths.collection(path)
        val result = Rows.list(target.spec.name, queries((max ?: 500L).toInt().coerceIn(1, 5000)))
        val rows = result.optJSONArray("rows") ?: JSONArray()
        return (0 until rows.length()).map { i ->
            val row = rows.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = Json.toValue(row) as Map<String, Any?>
            val id = target.idOf(raw).ifEmpty { row.optString("\$id") }
            val data = Codec.decode(target.spec, row)
            // Firestore guardaba uid en likes, follows y bloqueados: es el mismo ID del documento.
            if (data["uid"] == null) data["uid"] = id
            DocumentSnapshot(id, DocumentReference("$path/$id"), data)
        }
    }

    internal suspend fun countRows(): Long {
        val target = Paths.collection(path)
        return Rows.list(target.spec.name, queries(1)).optLong("total", 0L)
    }

    fun get(): Task<QuerySnapshot> = Task { QuerySnapshot(run()) }

    fun addSnapshotListener(listener: (QuerySnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration {
        val table = Paths.collection(path).spec.name
        var last: List<Pair<String, Map<String, Any?>?>>? = null
        var active = true
        val debounced = Debounced {
            try {
                val docs = translateErrors { run() }
                val key = docs.map { it.reference.path to it.data }
                if (key != last) {
                    last = key
                    mainHandler.post { if (active) listener(QuerySnapshot(docs), null) }
                }
            } catch (e: FirebaseFirestoreException) {
                mainHandler.post { if (active) listener(null, e) }
            }
        }
        val registration = Hub.register(table) { debounced.trigger() }
        return ListenerRegistration {
            active = false
            registration.remove()
        }
    }
}

class CollectionReference internal constructor(path: String) : Query(path) {
    val id: String get() = path.substringAfterLast('/')

    fun document(): DocumentReference = DocumentReference("$path/${newId()}")
    fun document(id: String): DocumentReference = DocumentReference("$path/$id")

    fun add(data: Map<String, Any?>): Task<DocumentReference> {
        val ref = document()
        return Task {
            Writes.set(ref.path, data, null)
            ref
        }
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)
}

class DocumentReference internal constructor(val path: String) {
    val id: String get() = path.substringAfterLast('/')

    fun collection(name: String): CollectionReference = CollectionReference("$path/$name")

    internal suspend fun snapshot(): DocumentSnapshot {
        val target = Paths.doc(path)
        val row = Rows.get(target)
        return DocumentSnapshot(id, this, row?.let { Codec.decode(target.spec, it) })
    }

    internal fun snapshotBlocking(): DocumentSnapshot {
        val target = Paths.doc(path)
        val row = Rows.getBlocking(target)
        return DocumentSnapshot(id, this, row?.let { Codec.decode(target.spec, it) })
    }

    fun get(): Task<DocumentSnapshot> = Task { snapshot() }

    fun set(data: Map<String, Any?>): Task<Unit> = Task { Writes.set(path, data, null) }
    fun set(data: Map<String, Any?>, options: SetOptions): Task<Unit> = Task { Writes.set(path, data, options) }
    fun update(fields: Map<String, Any?>): Task<Unit> = Task { Writes.update(path, fields) }
    fun update(field: String, value: Any?, vararg more: Any?): Task<Unit> = update(pairsToMap(field, value, more))
    fun delete(): Task<Unit> = Task { Writes.delete(path) }

    fun addSnapshotListener(listener: (DocumentSnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration {
        val table = Paths.doc(path).spec.name
        var first = true
        var last: Map<String, Any?>? = null
        var active = true
        val debounced = Debounced {
            try {
                val snap = translateErrors { snapshot() }
                if (first || snap.data != last) {
                    first = false
                    last = snap.data
                    mainHandler.post { if (active) listener(snap, null) }
                }
            } catch (e: FirebaseFirestoreException) {
                mainHandler.post { if (active) listener(null, e) }
            }
        }
        val registration = Hub.register(table) { debounced.trigger() }
        return ListenerRegistration {
            active = false
            registration.remove()
        }
    }

    override fun equals(other: Any?): Boolean = other is DocumentReference && other.path == path
    override fun hashCode(): Int = path.hashCode()
}

class WriteBatch internal constructor() {
    private val ops = mutableListOf<suspend () -> Unit>()

    fun set(ref: DocumentReference, data: Map<String, Any?>): WriteBatch = apply { ops += { Writes.set(ref.path, data, null) } }
    fun set(ref: DocumentReference, data: Map<String, Any?>, options: SetOptions): WriteBatch = apply { ops += { Writes.set(ref.path, data, options) } }
    fun update(ref: DocumentReference, fields: Map<String, Any?>): WriteBatch = apply { ops += { Writes.update(ref.path, fields) } }
    fun update(ref: DocumentReference, field: String, value: Any?, vararg more: Any?): WriteBatch = update(ref, pairsToMap(field, value, more))
    fun delete(ref: DocumentReference): WriteBatch = apply { ops += { Writes.delete(ref.path) } }

    fun commit(): Task<Unit> {
        val pending = ops.toList()
        return Task { pending.forEach { it() } }
    }
}

/** Dentro de runTransaction: las lecturas van a la red; las escrituras se aplican en orden al final. */
class Transaction internal constructor() {
    private val ops = mutableListOf<suspend () -> Unit>()

    fun get(ref: DocumentReference): DocumentSnapshot = runBlocking { translateErrors { ref.snapshot() } }

    fun set(ref: DocumentReference, data: Map<String, Any?>): Transaction = apply { ops += { Writes.set(ref.path, data, null) } }
    fun set(ref: DocumentReference, data: Map<String, Any?>, options: SetOptions): Transaction = apply { ops += { Writes.set(ref.path, data, options) } }
    fun update(ref: DocumentReference, fields: Map<String, Any?>): Transaction = apply { ops += { Writes.update(ref.path, fields) } }
    fun update(ref: DocumentReference, field: String, value: Any?, vararg more: Any?): Transaction = update(ref, pairsToMap(field, value, more))
    fun delete(ref: DocumentReference): Transaction = apply { ops += { Writes.delete(ref.path) } }

    internal suspend fun commit() {
        ops.forEach { it() }
    }
}
