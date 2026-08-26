package com.remotemedia.app

import android.app.Application
import android.os.Build
import android.provider.Settings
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
            deviceName = friendlyDeviceName(),
        )

        // Fire the reconnect attempt as early as physically possible (process
        // start, before any UI inflates) -- Application.onCreate() runs once
        // per process, so this can't double-fire on a MainActivity recreation
        // (e.g. screen rotation).
        val last = pairingStore.getLastConnection()
        val token = last?.let { pairingStore.getToken(it.machineId) }
        if (last != null && token != null) {
            connectionRepository.connect(last.host, last.port, last.displayName, last.machineId)
        }
    }

    /** The Bluetooth/hotspot "device name" the user set in Android settings
     * (e.g. "Redmi de Luis") -- far more recognizable in the PC's paired-
     * devices list than Build.MODEL, which is just the cryptic internal
     * model number (e.g. "2412DPC0AG"). Falls back to that model number
     * only if the user never set a device name. */
    private fun friendlyDeviceName(): String {
        val settingsName = Settings.Global.getString(contentResolver, "device_name")
        if (!settingsName.isNullOrBlank()) return settingsName
        return Build.MODEL ?: "Android"
    }
}
