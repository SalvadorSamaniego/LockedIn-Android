package com.lockedin.app.db.remote

/*
 * Cómo se traducen las rutas estilo Firestore que usan los models a las tablas de Appwrite.
 *
 *   users/{uid}                         → users (fila = uid)
 *   profiles/{uid}                      → profiles (fila = uid)
 *   posts/{id}, challenges/{id}, reports/{id}
 *   users/{uid}/axisEntries|pointEvents|goals|notifications|challenges/{id}
 *                                       → axisEntries | pointEvents | goals | notifications | userChallenges
 *   users/{uid}/blocked/{target}        → blocked (userId, targetId)
 *   users/{uid}/following/{target}      → follows (followerId = uid, followingId = target)
 *   users/{uid}/followers/{follower}    → follows (followerId = follower, followingId = uid)  ← misma fila
 *   posts/{id}/comments/{id}            → comments
 *   posts/{id}/likes/{uid}              → likes (postId, userId)
 *   challenges/{id}/participants/{uid}  → participants (challengeId, uid)
 *
 * Las subcolecciones usan como ID de fila un hash de su ruta (Appwrite no tiene subcolecciones y
 * sus IDs se repetirían entre usuarios). El ID original se guarda en la columna `docId` o se
 * deduce de las columnas (targetId, followingId, userId, uid).
 */

internal class TableSpec(
    val name: String,
    val columns: Set<String>,
    /** Mapas o listas de mapas que se guardan como texto JSON. */
    val json: Set<String> = emptySet(),
    /** Contadores que mantiene la función `contadores` (no se escriben desde la app al actualizar). */
    val counters: Set<String> = emptySet(),
)

internal object Specs {
    val users = TableSpec(
        "users",
        setOf(
            "nombre", "email", "bio", "proposito", "photoURL", "racha", "rachaMax", "puntos", "ultimoDiaActivo",
            "comodinSemana", "retoDelDia", "pausaMes", "ejesFoco", "comunidades", "bienvenidaCompletada",
            "enfoqueSesiones", "enfoqueMinutos", "ejes", "recordatorio", "pausa", "autoevaluacion", "habitos", "habitosHoy", "avatarColor",
        ),
        json = setOf("ejes", "recordatorio", "pausa", "autoevaluacion", "habitos", "habitosHoy"),
    )
    val profiles = TableSpec(
        "profiles",
        setOf("nombre", "bio", "proposito", "photoURL", "racha", "rachaMax", "puntos", "ultimoDiaActivo", "comodinSemana", "comunidades", "ejes", "avatarColor"),
        json = setOf("ejes"),
    )
    val axisEntries = TableSpec("axisEntries", setOf("userId", "eje", "descripcion", "incremento", "docId"))
    val pointEvents = TableSpec("pointEvents", setOf("userId", "puntos", "motivo", "postId", "docId"))
    val blocked = TableSpec("blocked", setOf("userId", "targetId", "nombre"))
    val follows = TableSpec("follows", setOf("followerId", "followingId", "nombre", "photoURL"))
    val goals = TableSpec("goals", setOf("userId", "name", "axis", "deadline", "visibility", "steps", "docId"), json = setOf("steps"))
    val userChallenges = TableSpec(
        "userChallenges",
        setOf(
            "userId", "challengeId", "name", "hashtag", "axis", "description", "durationDays",
            "checkIns", "lastCheckIn", "racha", "visibility", "shared", "docId",
        ),
    )
    val challenges = TableSpec(
        "challenges",
        setOf("name", "hashtag", "axis", "description", "durationDays", "creatorUid", "creatorName", "participantCount"),
        counters = setOf("participantCount"),
    )
    val participants = TableSpec("participants", setOf("challengeId", "uid", "nombre", "photoURL", "checkIns", "lastCheckIn", "racha"))
    val posts = TableSpec(
        "posts",
        setOf("authorUid", "authorName", "authorPhotoURL", "text", "eje", "stat", "imageUrl", "visibility", "comunidad", "likes", "comments"),
        counters = setOf("likes", "comments"),
    )
    val comments = TableSpec("comments", setOf("postId", "authorUid", "authorName", "authorPhotoURL", "text", "docId"))
    val likes = TableSpec("likes", setOf("postId", "userId"))
    val notifications = TableSpec(
        "notifications",
        setOf("userId", "type", "fromUid", "fromName", "fromPhotoURL", "postId", "challengeId", "preview", "read", "docId"),
    )
    val reports = TableSpec("reports", setOf("type", "targetUid", "postId", "commentId", "reason", "preview", "reporterUid", "status"))

    val topLevel = mapOf(
        "users" to users, "profiles" to profiles, "posts" to posts, "challenges" to challenges, "reports" to reports,
    )

    /** Subcolecciones de users/{uid} que guardan su ID en `docId`. */
    val userOwned = mapOf(
        "axisEntries" to axisEntries, "pointEvents" to pointEvents, "goals" to goals,
        "notifications" to notifications, "challenges" to userChallenges,
    )
}

/** Una colección estilo Firestore ya traducida a su tabla. */
internal class CollectionTarget(
    val path: String,
    val spec: TableSpec,
    /** Filtros implícitos de la ruta (p. ej. userId = uid). */
    val filters: Map<String, String>,
    /** ID estilo Firestore de una fila. */
    val idOf: (Map<String, Any?>) -> String,
    /** Fila destino para un documento de esta colección. */
    val doc: (String) -> DocTarget,
)

/** Un documento estilo Firestore ya traducido a su fila. */
internal class DocTarget(
    val path: String,
    val spec: TableSpec,
    val rowId: String,
    val docId: String,
    /** Columnas que fija la ruta (dueño, padre, ID original). */
    val fixed: Map<String, Any?>,
)

internal object Paths {
    fun collection(path: String): CollectionTarget {
        val s = path.split('/')
        if (s.size == 1) {
            val spec = Specs.topLevel[s[0]] ?: unknown(path)
            return CollectionTarget(path, spec, emptyMap(), { it["\$id"] as? String ?: "" }) { id ->
                DocTarget("$path/$id", spec, if (isValidId(id)) id else hashId("$path/$id"), id, emptyMap())
            }
        }
        if (s.size != 3) unknown(path)
        val (parent, parentId, sub) = Triple(s[0], s[1], s[2])
        return when {
            parent == "users" && sub in Specs.userOwned -> {
                val spec = Specs.userOwned.getValue(sub)
                CollectionTarget(path, spec, mapOf("userId" to parentId), { it["docId"] as? String ?: "" }) { id ->
                    val fixed = mutableMapOf<String, Any?>("userId" to parentId, "docId" to id)
                    if (spec === Specs.userChallenges) fixed["challengeId"] = id
                    DocTarget("$path/$id", spec, hashId("$path/$id"), id, fixed)
                }
            }
            parent == "users" && sub == "blocked" ->
                CollectionTarget(path, Specs.blocked, mapOf("userId" to parentId), { it["targetId"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.blocked, hashId("blocked/$parentId/$id"), id, mapOf("userId" to parentId, "targetId" to id))
                }
            parent == "users" && sub == "following" ->
                CollectionTarget(path, Specs.follows, mapOf("followerId" to parentId), { it["followingId"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.follows, hashId("follows/$parentId/$id"), id, mapOf("followerId" to parentId, "followingId" to id))
                }
            parent == "users" && sub == "followers" ->
                CollectionTarget(path, Specs.follows, mapOf("followingId" to parentId), { it["followerId"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.follows, hashId("follows/$id/$parentId"), id, mapOf("followerId" to id, "followingId" to parentId))
                }
            parent == "posts" && sub == "comments" ->
                CollectionTarget(path, Specs.comments, mapOf("postId" to parentId), { it["docId"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.comments, hashId("$path/$id"), id, mapOf("postId" to parentId, "docId" to id))
                }
            parent == "posts" && sub == "likes" ->
                CollectionTarget(path, Specs.likes, mapOf("postId" to parentId), { it["userId"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.likes, hashId("likes/$parentId/$id"), id, mapOf("postId" to parentId, "userId" to id))
                }
            parent == "challenges" && sub == "participants" ->
                CollectionTarget(path, Specs.participants, mapOf("challengeId" to parentId), { it["uid"] as? String ?: "" }) { id ->
                    DocTarget("$path/$id", Specs.participants, hashId("participants/$parentId/$id"), id, mapOf("challengeId" to parentId, "uid" to id))
                }
            else -> unknown(path)
        }
    }

    fun doc(path: String): DocTarget {
        val parent = path.substringBeforeLast('/')
        return collection(parent).doc(path.substringAfterLast('/'))
    }

    private fun unknown(path: String): Nothing = throw IllegalArgumentException("Ruta sin tabla en Appwrite: $path")

    /**
     * Permisos de una fila nueva. La lectura de cada tabla ya la da la tabla (users, profiles…);
     * aquí va lo que depende del dueño.
     */
    fun permissions(target: DocTarget, columns: Map<String, Any?>, me: String?): List<String> {
        fun col(name: String) = columns[name] as? String ?: target.fixed[name] as? String ?: ""
        return when (target.spec) {
            Specs.users -> Perm.owner(target.docId)
            Specs.profiles -> listOf(Perm.update(Perm.user(target.docId)), Perm.delete(Perm.user(target.docId)))
            Specs.axisEntries, Specs.pointEvents, Specs.goals, Specs.userChallenges, Specs.blocked -> Perm.owner(col("userId"))
            Specs.notifications -> {
                val recipient = col("userId")
                val list = Perm.owner(recipient).toMutableList()
                if (me != null && me != recipient) {
                    list += Perm.update(Perm.user(me))
                    list += Perm.delete(Perm.user(me))
                }
                list
            }
            Specs.follows -> listOf(
                Perm.update(Perm.user(col("followerId"))),
                Perm.delete(Perm.user(col("followerId"))),
                Perm.delete(Perm.user(col("followingId"))),
            ).distinct()
            Specs.participants -> listOf(Perm.update(Perm.user(col("uid"))), Perm.delete(Perm.user(col("uid"))))
            Specs.posts -> {
                val author = col("authorUid")
                // "Solo yo": solo el autor la lee. Público y Amigos: cualquiera con sesión (la app filtra Amigos).
                val read = if (col("visibility") == "Solo yo") Perm.read(Perm.user(author)) else Perm.read(Perm.USERS)
                listOf(read, Perm.update(Perm.user(author)), Perm.delete(Perm.user(author)))
            }
            Specs.comments -> listOf(Perm.delete(Perm.user(col("authorUid"))))
            Specs.likes -> Perm.owner(col("userId"))
            Specs.challenges -> listOf(Perm.update(Perm.user(col("creatorUid"))))
            else -> emptyList()
        }
    }
}
