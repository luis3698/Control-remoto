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

    private val _discovered = MutableStateFlow<List<DiscoveredPc>>(emptyList())
    val discovered: StateFlow<List<DiscoveredPc>> = _discovered.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun scan() {
        viewModelScope.launch {
            _isScanning.value = true
            _discovered.value = discoveryClient.discover()
            _isScanning.value = false
        }
    }

    fun connectTo(host: String, port: Int) {
        repository.connect(host, port)
    }

    fun submitPin(pin: String) {
        repository.submitPin(pin)
    }
}
