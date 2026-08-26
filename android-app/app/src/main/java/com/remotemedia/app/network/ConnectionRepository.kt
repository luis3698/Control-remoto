package com.remotemedia.app.network

import com.remotemedia.app.pairing.PairingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

private const val MAX_RETRIES = 6
private const val RETRY_BASE_DELAY_MS = 2000L
private const val RETRY_MAX_DELAY_MS = 15000L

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
    private var retryJob: Job? = null
    private var retryAttempt = 0
    private var currentHost: String = ""
    private var currentPort: Int = 0
    // Known ahead of connecting when it came from a QR scan or the
    // discovered-PCs list; learned from the server's pair_result otherwise
    // (plain manual-IP + PIN entry). Used instead of currentHost to look up
    // a saved token, since machine_id survives the PC's IP changing but a
    // host-keyed lookup does not.
    private var currentMachineId: String? = null
    private var lastConnectionSaved: Boolean = false

    /** Public entry point -- always a fresh attempt, resets any pending
     * retry backoff from a previous, unrelated connection. */
    fun connect(host: String, port: Int, displayName: String = host, machineId: String? = null) {
        retryAttempt = 0
        connectInternal(host, port, displayName, machineId)
    }

    private fun connectInternal(host: String, port: Int, displayName: String, machineId: String?) {
        retryJob?.cancel()
        retryJob = null
        currentHost = host
        currentPort = port
        currentMachineId = machineId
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
                    is WsEvent.Open -> {
                        retryAttempt = 0
                        onOpen(host)
                    }
                    is WsEvent.Message -> onMessage(event.raw)
                    is WsEvent.Closed -> handleTransientFailure("Conexion cerrada: ${event.reason}")
                    is WsEvent.Failure -> handleTransientFailure(event.error.message ?: "Error de conexion")
                }
            }
        }
    }

    /** Only for socket-level disruptions (dropped connection, network
     * blip) -- NOT for explicit rejections like a wrong PIN, which need
     * the user to act rather than being silently retried forever. */
    private fun handleTransientFailure(message: String) {
        _connectionState.value = ConnectionState.Failed(message)
        scheduleRetry()
    }

    private fun scheduleRetry() {
        if (retryAttempt >= MAX_RETRIES) return
        retryAttempt++
        val delayMs = (RETRY_BASE_DELAY_MS * retryAttempt).coerceAtMost(RETRY_MAX_DELAY_MS)
        val host = currentHost
        val port = currentPort
        val name = _displayName.value
        val machineId = currentMachineId
        retryJob = scope.launch {
            delay(delayMs)
            connectInternal(host, port, name, machineId)
        }
    }

    private fun onOpen(host: String) {
        val savedToken = currentMachineId?.let { pairingStore.getToken(it) }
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

    fun sendMouseClick(button: String = "left", count: Int = 1) {
        sendEnvelope(MessageType.MOUSE_CLICK) {
            put("button", button)
            put("count", count)
        }
    }

    fun sendMouseScroll(amount: Int) {
        sendEnvelope(MessageType.MOUSE_SCROLL) {
            put("amount", amount)
        }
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
                    // machine_id normally arrives already via the QR/discovery
                    // payload, but plain manual-IP pairing never had one until
                    // now -- either way, the server's answer is authoritative.
                    result.machine_id?.let { currentMachineId = it }
                    val tokenKey = currentMachineId
                    if (tokenKey != null) {
                        pairingStore.saveToken(tokenKey, result.token)
                    }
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
                    currentMachineId?.let { pairingStore.clearToken(it) }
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
        val machineId = currentMachineId ?: return
        lastConnectionSaved = true
        pairingStore.saveLastConnection(currentHost, currentPort, _displayName.value, machineId)
    }

    fun disconnect() {
        retryJob?.cancel()
        retryJob = null
        listenJob?.cancel()
        wsClient?.close()
        _connectionState.value = ConnectionState.Idle
        _sessions.value = emptyList()
    }
}
