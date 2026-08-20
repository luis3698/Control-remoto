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
    }
}
