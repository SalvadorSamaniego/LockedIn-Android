package com.lockedin.app.db.remote

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Realtime de Appwrite: una sola conexión WebSocket con una suscripción por tabla.
 * Cuando llega un evento de una tabla, el Hub vuelve a correr las consultas que la escuchan.
 * Si la conexión se cae, se reconecta sola; si nunca conecta, la app sigue funcionando y se
 * actualiza con sus propias escrituras.
 */
internal object RealtimeSocket {
    private val tables = ConcurrentHashMap.newKeySet<String>()
    private val lock = Any()
    private var socket: WebSocket? = null
    private var connected = false
    private var attempts = 0
    private var reconnectJob: Job? = null
    private var heartbeat: Job? = null

    private fun channel(table: String) = "tablesdb.${AppwriteConfig.DATABASE}.tables.$table.rows"

    fun watch(table: String) {
        val isNew = tables.add(table)
        synchronized(lock) {
            if (socket == null) connect()
            else if (isNew && connected) sendSubscribe(listOf(table))
        }
    }

    /** Al iniciar o cerrar sesión: se reconecta para usar la cookie nueva. */
    fun restart() {
        synchronized(lock) {
            socket?.close(1000, null)
            socket = null
            connected = false
            if (tables.isNotEmpty()) connect()
        }
    }

    private fun connect() {
        if (!runCatching { Http.client }.isSuccess) return
        val url = AppwriteConfig.endpoint.replaceFirst("https://", "wss://").replaceFirst("http://", "ws://") +
            "/realtime?project=" + encodePath(AppwriteConfig.project)
        val request = Request.Builder().url(url).header("Origin", "appwrite-android://com.lockedin.app").build()
        socket = Http.client.newWebSocket(request, Listener())
    }

    private fun sendSubscribe(list: List<String>) {
        val ws = socket ?: return
        val data = JSONArray()
        list.forEach { table ->
            data.put(JSONObject().put("subscriptionId", table).put("channels", JSONArray().put(channel(table))).put("queries", JSONArray()))
        }
        ws.send(JSONObject().put("type", "subscribe").put("data", data).toString())
    }

    /** Appwrite cierra las conexiones calladas: un ping cada 20 s la mantiene viva. */
    private fun startHeartbeat() {
        heartbeat?.cancel()
        heartbeat = taskScope.launch {
            while (true) {
                delay(20_000)
                val ws = synchronized(lock) { socket } ?: break
                ws.send("""{"type":"ping"}""")
            }
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        if (tables.isEmpty()) return
        val wait = when {
            attempts < 5 -> 1_000L
            attempts < 15 -> 5_000L
            else -> 30_000L
        }
        attempts += 1
        reconnectJob = taskScope.launch {
            delay(wait)
            synchronized(lock) { if (socket == null) connect() }
        }
    }

    private class Listener : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            val message = runCatching { JSONObject(text) }.getOrNull() ?: return
            when (message.optString("type")) {
                "connected" -> synchronized(lock) {
                    if (webSocket != socket) return
                    connected = true
                    attempts = 0
                    sendSubscribe(tables.toList())
                    startHeartbeat()
                }
                "event" -> {
                    val channels = message.optJSONObject("data")?.optJSONArray("channels") ?: return
                    val touched = mutableSetOf<String>()
                    for (i in 0 until channels.length()) {
                        val parts = channels.optString(i).split('.')
                        // tablesdb.lockedin.tables.<tabla>.rows[...]
                        if (parts.size >= 5 && parts[0] == "tablesdb" && parts[2] == "tables") touched += parts[3]
                    }
                    touched.forEach { Hub.changed(it) }
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            synchronized(lock) {
                if (webSocket != socket) return
                socket = null
                connected = false
            }
            scheduleReconnect()
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            synchronized(lock) {
                if (webSocket != socket) return
                socket = null
                connected = false
            }
            scheduleReconnect()
        }
    }
}
