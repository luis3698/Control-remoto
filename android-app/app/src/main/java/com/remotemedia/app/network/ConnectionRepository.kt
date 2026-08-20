package com.remotemedia.app.network

import com.remotemedia.app.pairing.PairingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

sealed class ConnectionState {
    data object Idle : ConnectionState()
    data object Connecting : ConnectionState()
    data object AwaitingPairing : ConnectionState()
    data object Connected : ConnectionState()
    data class Failed(val message: String) : ConnectionState()
}

/**
 * Single source of truth for the connection to the PC: owns the WebSocket,
 * drives the auth/pairing handshake, and exposes the active session list
 * to the UI.
 */
class ConnectionRepository(
    private val scope: CoroutineScope,
    private val pairingStore: PairingStore,
    private val deviceId: String,
    private val deviceName: String,
    private val wsClientFactory: () -> WebSocketClient = { WebSocketClient() },
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _sessions = MutableStateFlow<List<SessionInfo>>(emptyList())
    val sessions: StateFlow<List<SessionInfo>> = _sessions.asStateFlow()

    private val _displayName = MutableStateFlow("")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private var wsClient: WebSocketClient? = null
    private var listenJob: Job? = null
    private var currentHost: String = ""
    private var currentPort: Int = 0
    private var lastConnectionSaved: Boolean = false

    fun connect(host: String, port: Int, displayName: String = host) {
        currentHost = host
        currentPort = port
        lastConnectionSaved = false
        _displayName.value = displayName
        _connectionState.value = ConnectionState.Connecting
        _sessions.value = emptyList()

        val client = wsClientFactory()
        wsClient = client
        listenJob?.cancel()
        listenJob = scope.launch {
            client.connect("ws://$host:$port/").collect { event ->
                when (event) {
                    is WsEvent.Open -> onOpen(host)
                    is WsEvent.Message -> onMessage(event.raw)
                    is WsEvent.Closed -> _connectionState.value = ConnectionState.Failed("Conexion cerrada: ${event.reason}")
                    is WsEvent.Failure -> _connectionState.value =
                        ConnectionState.Failed(event.error.message ?: "Error de conexion")
                }
            }
        }
    }

    private fun onOpen(host: String) {
        val savedToken = pairingStore.getToken(host)
        if (savedToken != null) {
            sendAuth(savedToken)
        } else {
            _connectionState.value = ConnectionState.AwaitingPairing
        }
    }

    private fun sendAuth(token: String) {
        sendEnvelope(MessageType.AUTH) {
            put("token", token)
            put("device_id", deviceId)
        }
    }

    fun submitPin(pin: String) {
        sendEnvelope(MessageType.PAIR_REQUEST) {
            put("pin", pin)
            put("device_name", deviceName)
            put("device_id", deviceId)
        }
    }

    /** sessionId is required for per-session actions (play_pause/next/previous/
     * fast_forward/rewind) and ignored for global ones (volume_up/volume_down/mute). */
    fun sendCommand(action: String, sessionId: String? = null) {
        val id = "cmd-${System.currentTimeMillis()}"
        val message = buildJsonObject {
            put("type", MessageType.COMMAND)
            put("id", id)
            putJsonObject("payload") {
                put("action", action)
                if (sessionId != null) put("session_id", sessionId)
            }
        }
        wsClient?.send(json.encodeToString(JsonObject.serializer(), message))
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        sendEnvelope(MessageType.MOUSE_MOVE) {
            put("dx", dx)
            put("dy", dy)
        }
    }

    fun sendMouseClick() {
        sendEnvelope(MessageType.MOUSE_CLICK) {}
    }

    private fun sendEnvelope(type: String, payloadBuilder: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit) {
        val message = buildJsonObject {
            put("type", type)
            putJsonObject("payload", payloadBuilder)
        }
        wsClient?.send(json.encodeToString(JsonObject.serializer(), message))
    }

    private fun onMessage(raw: String) {
        val obj = json.parseToJsonElement(raw).jsonObject
        val payload = obj["payload"]
        when (obj["type"]?.jsonPrimitive?.content) {
            MessageType.SESSIONS -> {
                if (payload == null) return
                _sessions.value = json.decodeFromJsonElement<SessionsPayload>(payload).sessions
                _connectionState.value = ConnectionState.Connected
                rememberLastConnectionOnce()
            }

            MessageType.PAIR_RESULT -> {
                if (payload == null) return
                val result = json.decodeFromJsonElement<PairResultPayload>(payload)
                if (result.success && result.token != null) {
                    pairingStore.saveToken(currentHost, result.token)
                    _connectionState.value = ConnectionState.Connected
                    rememberLastConnectionOnce()
                } else {
                    _connectionState.value = ConnectionState.Failed(result.error ?: "PIN invalido")
                }
            }

            MessageType.ERROR -> {
                if (payload == null) return
                val err = json.decodeFromJsonElement<ErrorPayload>(payload)
                if (err.code == ErrorCode.AUTH_REQUIRED) {
                    _connectionState.value = ConnectionState.AwaitingPairing
                } else if (err.code == ErrorCode.REVOKED) {
                    pairingStore.clearToken(currentHost)
                    pairingStore.clearLastConnection()
                    _connectionState.value = ConnectionState.AwaitingPairing
                } else {
                    _connectionState.value = ConnectionState.Failed(err.message)
                }
            }

            MessageType.COMMAND_ACK -> {
                // No-op: the next sessions push confirms the real state.
            }
        }
    }

    /** Only writes once per successful connection, not on every sessions push
     * (those arrive on every SMTC change on the PC). */
    private fun rememberLastConnectionOnce() {
        if (lastConnectionSaved) return
        lastConnectionSaved = true
        pairingStore.saveLastConnection(currentHost, currentPort, _displayName.value)
    }

    fun disconnect() {
        listenJob?.cancel()
        wsClient?.close()
        _connectionState.value = ConnectionState.Idle
        _sessions.value = emptyList()
    }
}
