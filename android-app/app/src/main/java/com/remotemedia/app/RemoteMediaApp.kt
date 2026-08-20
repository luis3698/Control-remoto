package com.remotemedia.app

import android.app.Application
import android.os.Build
import com.remotemedia.app.discovery.UdpDiscoveryClient
import com.remotemedia.app.network.ConnectionRepository
import com.remotemedia.app.pairing.PairingStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

class RemoteMediaApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob())

    lateinit var pairingStore: PairingStore
        private set
    lateinit var discoveryClient: UdpDiscoveryClient
        private set
    lateinit var connectionRepository: ConnectionRepository
        private set

    override fun onCreate() {
        super.onCreate()
        pairingStore = PairingStore(this)
        val deviceId = pairingStore.getOrCreateDeviceId()
        discoveryClient = UdpDiscoveryClient(this, clientId = deviceId)
        connectionRepository = ConnectionRepository(
            scope = appScope,
            pairingStore = pairingStore,
            deviceId = deviceId,
            deviceName = Build.MODEL ?: "Android",
        )

        // Fire the reconnect attempt as early as physically possible (process
        // start, before any UI inflates) -- Application.onCreate() runs once
        // per process, so this can't double-fire on a MainActivity recreation
        // (e.g. screen rotation).
        val last = pairingStore.getLastConnection()
        val token = last?.let { pairingStore.getToken(it.host) }
        if (last != null && token != null) {
            connectionRepository.connect(last.host, last.port, last.displayName)
        }
    }
}
