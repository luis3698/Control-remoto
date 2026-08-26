package com.remotemedia.app.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.remotemedia.app.discovery.DiscoveredPc
import com.remotemedia.app.discovery.UdpDiscoveryClient
import com.remotemedia.app.network.ConnectionRepository
import com.remotemedia.app.network.ConnectionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PairingViewModel(
    private val repository: ConnectionRepository,
    private val discoveryClient: UdpDiscoveryClient,
) : ViewModel() {

    val connectionState: StateFlow<ConnectionState> = repository.connectionState
    val connectingToName: StateFlow<String> = repository.displayName

    private val _discovered = MutableStateFlow<List<DiscoveredPc>>(emptyList())
    val discovered: StateFlow<List<DiscoveredPc>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    // Set by pairViaQr(); consumed the moment the connection reaches
    // AwaitingPairing, so scanning a QR code completes the whole
    // connect-then-PIN handshake without the user typing anything.
    private var pendingQrPin: String? = null

    init {
        viewModelScope.launch {
            connectionState.collect { state ->
                val pin = pendingQrPin
                if (pin != null && state is ConnectionState.AwaitingPairing) {
                    pendingQrPin = null
                    repository.submitPin(pin)
                }
            }
        }
    }

    fun scan() {
        viewModelScope.launch {
            _isScanning.value = true
            _discovered.value = discoveryClient.discover()
            _isScanning.value = false
        }
    }

    fun connectTo(host: String, port: Int, displayName: String = host, machineId: String? = null) {
        // A prior QR attempt (different PC, or one that never got past
        // Connecting) must not leak into this unrelated connection --
        // otherwise a stale PIN could get auto-submitted later if the
        // state happens to pass through AwaitingPairing again.
        pendingQrPin = null
        repository.connect(host, port, displayName, machineId)
    }

    fun pairViaQr(ip: String, port: Int, pin: String, machineId: String) {
        pendingQrPin = pin
        repository.connect(ip, port, ip, machineId)
    }

    fun submitPin(pin: String) {
        pendingQrPin = null
        repository.submitPin(pin)
    }
}
