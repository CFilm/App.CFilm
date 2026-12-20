package com.cfilm.app.data.remote

import android.util.Log
import com.cfilm.app.ui.utils.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.*
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebSocketManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val notificationHelper: NotificationHelper
) {
    private var webSocket: WebSocket? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var currentUserId: String? = null
    private var isConnected = false

    fun connect(userId: String) {
        if (isConnected && currentUserId == userId) return
        disconnect()

        currentUserId = userId
        val wsUrl = "wss://app.cfilm.site/ws?userId=$userId"
        val request = Request.Builder().url(wsUrl).build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                Log.d("WebSocketManager", "WebSocket connected for user: $userId")
                val authJson = JSONObject().apply {
                    put("event", "auth")
                    put("userId", userId)
                }
                webSocket.send(authJson.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                Log.d("WebSocketManager", "WebSocket message received: $text")
                scope.launch {
                    handleIncomingEvent(text)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                Log.d("WebSocketManager", "WebSocket closed: $reason (code=$code)")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                Log.e("WebSocketManager", "WebSocket failure: ${t.message}", t)
            }
        })
    }

    private fun handleIncomingEvent(jsonText: String) {
        try {
            val json = JSONObject(jsonText)
            val eventType = json.optString("event", "")
            val title = json.optString("title", "Nuevo Estreno / Episodio")
            val season = if (json.has("season")) json.getInt("season") else null
            val episode = if (json.has("episode")) json.getInt("episode") else null
            val movieId = json.optInt("movieId", 0)
            val imageUrl = json.optString("imageUrl", null)

            when (eventType) {
                "new_episode", "premiere", "content_update" -> {
                    Log.d("WebSocketManager", "Real-time streaming event '$eventType' received for: $title")
                    notificationHelper.showNewEpisodeNotification(
                        movieTitle = title,
                        season = season,
                        episode = episode,
                        movieId = movieId,
                        imageUrl = imageUrl
                    )
                }
                else -> {
                    Log.d("WebSocketManager", "General WebSocket event: $eventType")
                }
            }
        } catch (e: Exception) {
            Log.e("WebSocketManager", "Error parsing WebSocket event: ${e.message}")
        }
    }

    fun disconnect() {
        try {
            webSocket?.close(1000, "Session ended")
            webSocket = null
            isConnected = false
            currentUserId = null
            Log.d("WebSocketManager", "WebSocket disconnected")
        } catch (e: Exception) {
            Log.e("WebSocketManager", "Error disconnecting WebSocket: ${e.message}")
        }
    }
}
