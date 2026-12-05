package com.lockedin.app.db.local

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID
import java.util.concurrent.Executors

/*
 * Base de datos LOCAL con la misma forma que Firestore (colecciones, documentos, consultas,
 * listeners, lotes y transacciones). Los models no cambian: solo importan estas clases en
 * lugar de las de com.google.firebase.firestore.
 *
 * Todo vive en memoria y se guarda en un JSON dentro del almacenamiento privado de la app
 * (files/lockedin-db.json). Para volver a Firebase basta regresar los imports.
 */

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
    enum class Code { NOT_FOUND, PERMISSION_DENIED, ABORTED, UNKNOWN }
}

fun interface ListenerRegistration {
    fun remove()
}

/** Resultado de una operación. Se resuelve al momento (no hay red): await() solo lo entrega. */
class Task<T> internal constructor(private val result: Result<T>) {
    suspend fun await(): T = result.getOrThrow()

    internal companion object {
        fun <T> of(block: () -> T): Task<T> = Task(runCatching(block))
    }
}

// --- Almacén ----------------------------------------------------------------------------------

/** Documentos por ruta completa ("users/abc", "users/abc/goals/xyz"). */
internal object Store {
    private val lock = Any()
    private var docs = HashMap<String, MutableMap<String, Any?>>()
    private var file: File? = null
    private val writer = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<() -> Unit>()

    fun open(context: Context) = synchronized(lock) {
        if (file != null) return
        val f = File(context.filesDir, "lockedin-db.json")
        file = f
        if (f.exists()) {
            runCatching {
                val root = JSONObject(f.readText())
                root.keys().forEach { path -> docs[path] = Json.toMap(root.getJSONObject(path)) }
            }
        }
    }

    fun read(path: String): Map<String, Any?>? = synchronized(lock) { docs[path]?.let { deepCopy(it) } }

    /** Documentos hijos directos de una colección. */
    fun children(collection: String): List<Pair<String, Map<String, Any?>>> = synchronized(lock) {
        val prefix = "$collection/"
        docs.entries
            .filter { it.key.startsWith(prefix) && !it.key.substring(prefix.length).contains('/') }
            .map { it.key to deepCopy(it.value) }
    }

    /** Ejecuta cambios de forma atómica: si algo falla, se deshace todo. */
    fun <T> atomically(block: () -> T): T {
        val result = synchronized(lock) {
            val backup = HashMap(docs.mapValues { deepCopy(it.value) })
            try {
                block()
            } catch (e: Throwable) {
                docs = backup
                throw e
            }
        }
        changed()
        return result
    }

    fun put(path: String, data: Map<String, Any?>) = synchronized(lock) { docs[path] = data.toMutableMap() }
    fun remove(path: String) = synchronized(lock) { docs.remove(path) }
    fun raw(path: String): MutableMap<String, Any?>? = synchronized(lock) { docs[path] }

    fun addListener(listener: () -> Unit): ListenerRegistration {
        synchronized(lock) { listeners += listener }
        main.post(listener)
        return ListenerRegistration { synchronized(lock) { listeners -= listener } }
    }

    private fun changed() {
        val toNotify = synchronized(lock) { listeners.toList() }
        main.post { toNotify.forEach { it() } }
        save()
    }

    private fun save() {
        val target = file ?: return
        val json = synchronized(lock) {
            JSONObject().apply { docs.forEach { (path, data) -> put(path, Json.fromMap(data)) } }.toString()
        }
        writer.execute {
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(json)
            tmp.renameTo(target)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun deepCopy(value: Map<String, Any?>): MutableMap<String, Any?> =
        value.mapValuesTo(LinkedHashMap()) { (_, v) -> copyValue(v) }

    @Suppress("UNCHECKED_CAST")
    private fun copyValue(v: Any?): Any? = when (v) {
        is Map<*, *> -> deepCopy(v as Map<String, Any?>)
        is List<*> -> v.map { copyValue(it) }
        else -> v
    }
}

/** Conversión a JSON: las fechas se guardan como {"__ts": millis}. */
private object Json {
    fun fromMap(map: Map<String, Any?>): JSONObject = JSONObject().apply { map.forEach { (k, v) -> put(k, from(v)) } }

    private fun from(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Timestamp -> JSONObject().put("__ts", v.millis)
        is Map<*, *> -> JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), from(x)) } }
        is List<*> -> JSONArray().apply { v.forEach { put(from(it)) } }
        else -> v
    }

    fun toMap(obj: JSONObject): MutableMap<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        obj.keys().forEach { k -> out[k] = to(obj.get(k)) }
        return out
    }

    private fun to(v: Any?): Any? = when (v) {
        JSONObject.NULL, null -> null
        is JSONObject -> if (v.length() == 1 && v.has("__ts")) Timestamp(v.getLong("__ts")) else toMap(v)
        is JSONArray -> (0 until v.length()).map { to(v.get(it)) }
        is Int -> v.toLong()
        else -> v
    }
}

// --- Escritura de valores ---------------------------------------------------------------------

/** Normaliza números (Int → Long) y copia listas y mapas, como hace Firestore al guardar. */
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

/** Aplica un valor (o un FieldValue) sobre el valor actual. */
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
    is Map<*, *> -> value.entries.associateTo(LinkedHashMap()) { (k, x) ->
        k.toString() to resolve((current as? Map<*, *>)?.get(k), x)
    }
    else -> normalize(value)
}

@Suppress("UNCHECKED_CAST")
private fun applyFields(target: MutableMap<String, Any?>, fields: Map<String, Any?>, dotted: Boolean) {
    fields.forEach { (key, value) ->
        val parts = if (dotted) key.split('.') else listOf(key)
        var node = target
        parts.dropLast(1).forEach { part ->
            val next = node[part] as? MutableMap<String, Any?> ?: LinkedHashMap<String, Any?>().also { node[part] = it }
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
        if (v is Map<*, *> && existing is MutableMap<*, *>) mergeInto(existing as MutableMap<String, Any?>, v as Map<String, Any?>)
        else if (v is FieldValue.Delete) target.remove(k)
        else target[k] = resolve(existing, v)
    }
}

private fun pairsToMap(field: String, value: Any?, more: Array<out Any?>): Map<String, Any?> {
    val map = linkedMapOf(field to value)
    more.toList().chunked(2).forEach { (k, v) -> map[k as String] = v }
    return map
}

internal object Writes {
    fun set(path: String, data: Map<String, Any?>, options: SetOptions?) {
        val existing = Store.raw(path)
        if (options?.merge == true && existing != null) {
            mergeInto(existing, data)
        } else {
            val fresh = LinkedHashMap<String, Any?>()
            applyFields(fresh, data, dotted = false)
            Store.put(path, fresh)
        }
    }

    fun update(path: String, fields: Map<String, Any?>) {
        val existing = Store.raw(path)
            ?: throw FirebaseFirestoreException("No existe el documento $path", FirebaseFirestoreException.Code.NOT_FOUND)
        applyFields(existing, fields, dotted = true)
    }

    fun delete(path: String) {
        Store.remove(path)
    }
}

// --- API estilo Firestore ---------------------------------------------------------------------

class FirebaseFirestore internal constructor() {
    fun collection(path: String): CollectionReference = CollectionReference(path)
    fun batch(): WriteBatch = WriteBatch()

    fun <T> runTransaction(block: (Transaction) -> T): Task<T> = Task.of { Store.atomically { block(Transaction()) } }

    companion object {
        private val instance = FirebaseFirestore()

        /** Abre (o crea) el archivo local de datos. */
        fun getInstance(context: Context): FirebaseFirestore {
            Store.open(context)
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
        Task.of { AggregateQuerySnapshot(query.run().size.toLong()) }
}

internal sealed class Filter {
    abstract fun matches(doc: DocumentSnapshot): Boolean

    class Equal(val field: String, val value: Any?) : Filter() {
        override fun matches(doc: DocumentSnapshot) = doc.get(field) == normalize(value)
    }

    class ArrayContains(val field: String, val value: Any?) : Filter() {
        override fun matches(doc: DocumentSnapshot) = (doc.get(field) as? List<*>)?.contains(normalize(value)) == true
    }
}

private fun compareValues(a: Any?, b: Any?): Int = when {
    a is Number && b is Number -> a.toDouble().compareTo(b.toDouble())
    a is Timestamp && b is Timestamp -> a.compareTo(b)
    a is String && b is String -> a.compareTo(b)
    a is Boolean && b is Boolean -> a.compareTo(b)
    else -> 0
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

    internal fun run(): List<DocumentSnapshot> {
        var list = Store.children(path).map { (full, data) ->
            val id = full.substringAfterLast('/')
            DocumentSnapshot(id, DocumentReference(full), data)
        }.filter { doc -> filters.all { it.matches(doc) } }
        // Como Firestore: ordenar por un campo deja fuera los documentos que no lo tienen.
        orders.forEach { (field, _) -> list = list.filter { it.get(field) != null } }
        if (orders.isNotEmpty()) {
            list = list.sortedWith { a, b ->
                orders.firstNotNullOfOrNull { (field, dir) ->
                    val c = compareValues(a.get(field), b.get(field))
                    if (c == 0) null else if (dir == Direction.DESCENDING) -c else c
                } ?: 0
            }
        }
        return max?.let { list.take(it.toInt()) } ?: list
    }

    fun get(): Task<QuerySnapshot> = Task.of { QuerySnapshot(run()) }

    fun addSnapshotListener(listener: (QuerySnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration {
        var last: List<Pair<String, Map<String, Any?>?>>? = null
        return Store.addListener {
            val docs = run()
            val key = docs.map { it.reference.path to it.data }
            if (key != last) {
                last = key
                listener(QuerySnapshot(docs), null)
            }
        }
    }
}

class CollectionReference internal constructor(path: String) : Query(path) {
    val id: String get() = path.substringAfterLast('/')

    fun document(): DocumentReference = DocumentReference("$path/${newId()}")
    fun document(id: String): DocumentReference = DocumentReference("$path/$id")

    fun add(data: Map<String, Any?>): Task<DocumentReference> = Task.of {
        val ref = document()
        Store.atomically { Writes.set(ref.path, data, null) }
        ref
    }

    private fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(20)
}

class DocumentReference internal constructor(val path: String) {
    val id: String get() = path.substringAfterLast('/')

    fun collection(name: String): CollectionReference = CollectionReference("$path/$name")

    internal fun snapshot(): DocumentSnapshot = DocumentSnapshot(id, this, Store.read(path))

    fun get(): Task<DocumentSnapshot> = Task.of { snapshot() }

    fun set(data: Map<String, Any?>): Task<Unit> = Task.of { Store.atomically { Writes.set(path, data, null) } }
    fun set(data: Map<String, Any?>, options: SetOptions): Task<Unit> = Task.of { Store.atomically { Writes.set(path, data, options) } }
    fun update(fields: Map<String, Any?>): Task<Unit> = Task.of { Store.atomically { Writes.update(path, fields) } }
    fun update(field: String, value: Any?, vararg more: Any?): Task<Unit> = update(pairsToMap(field, value, more))
    fun delete(): Task<Unit> = Task.of { Store.atomically { Writes.delete(path) } }

    fun addSnapshotListener(listener: (DocumentSnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration {
        var first = true
        var last: Map<String, Any?>? = null
        return Store.addListener {
            val snap = snapshot()
            if (first || snap.data != last) {
                first = false
                last = snap.data
                listener(snap, null)
            }
        }
    }

    override fun equals(other: Any?): Boolean = other is DocumentReference && other.path == path
    override fun hashCode(): Int = path.hashCode()
}

class WriteBatch internal constructor() {
    private val ops = mutableListOf<() -> Unit>()

    fun set(ref: DocumentReference, data: Map<String, Any?>): WriteBatch = apply { ops += { Writes.set(ref.path, data, null) } }
    fun set(ref: DocumentReference, data: Map<String, Any?>, options: SetOptions): WriteBatch = apply { ops += { Writes.set(ref.path, data, options) } }
    fun update(ref: DocumentReference, fields: Map<String, Any?>): WriteBatch = apply { ops += { Writes.update(ref.path, fields) } }
    fun update(ref: DocumentReference, field: String, value: Any?, vararg more: Any?): WriteBatch = update(ref, pairsToMap(field, value, more))
    fun delete(ref: DocumentReference): WriteBatch = apply { ops += { Writes.delete(ref.path) } }

    fun commit(): Task<Unit> = Task.of { Store.atomically { ops.forEach { it() } } }
}

/** Dentro de runTransaction: lecturas y escrituras se aplican al momento, todo o nada. */
class Transaction internal constructor() {
    fun get(ref: DocumentReference): DocumentSnapshot = ref.snapshot()
    fun set(ref: DocumentReference, data: Map<String, Any?>): Transaction = apply { Writes.set(ref.path, data, null) }
    fun set(ref: DocumentReference, data: Map<String, Any?>, options: SetOptions): Transaction = apply { Writes.set(ref.path, data, options) }
    fun update(ref: DocumentReference, fields: Map<String, Any?>): Transaction = apply { Writes.update(ref.path, fields) }
    fun update(ref: DocumentReference, field: String, value: Any?, vararg more: Any?): Transaction = update(ref, pairsToMap(field, value, more))
    fun delete(ref: DocumentReference): Transaction = apply { Writes.delete(ref.path) }
}
