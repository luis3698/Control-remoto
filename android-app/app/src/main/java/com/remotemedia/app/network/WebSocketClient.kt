package com.remotemedia.app.network

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed class WsEvent {
    data object Open : WsEvent()
    data class Message(val raw: String) : WsEvent()
    data class Closed(val reason: String) : WsEvent()
    data class Failure(val error: Throwable) : WsEvent()
}

/** Thin wrapper around an OkHttp WebSocket exposed as a cold Flow of events. */
class WebSocketClient(private val client: OkHttpClient = OkHttpClient()) {
    private var socket: WebSocket? = null

    fun connect(url: String): Flow<WsEvent> = callbackFlow {
        val request = Request.Builder().url(url).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(WsEvent.Open)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                trySend(WsEvent.Message(text))
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                trySend(WsEvent.Closed(reason))
                close()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                trySend(WsEvent.Failure(t))
                close()
            }
        }
        socket = client.newWebSocket(request, listener)
        awaitClose {
            socket?.close(1000, "closing")
            socket = null
        }
    }

    fun send(text: String): Boolean = socket?.send(text) ?: false

    fun close() {
        socket?.close(1000, "client closing")
        socket = null
    }
}
