package com.remotemedia.app.pairing

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

private const val PREFS_NAME = "paired_pcs"
private const val DEVICE_ID_KEY = "device_id"
private const val LAST_HOST_KEY = "last_host"
private const val LAST_PORT_KEY = "last_port"
private const val LAST_NAME_KEY = "last_display_name"
private const val LAST_MACHINE_ID_KEY = "last_machine_id"

data class LastConnection(val host: String, val port: Int, val displayName: String, val machineId: String)

/** Pairing tokens are keyed by the PC's persistent machine_id, not its IP --
 * IPs on this LAN can shift between the pairing moment and a later
 * reconnect/discovery (DHCP renewal, or a machine with more than one
 * network adapter reporting a different "local IP" from one call to the
 * next), so an IP-keyed token can silently miss even though the same PC
 * is right there. The last-connected PC, and this device's stable id, are
 * also stored here, encrypted at rest. */
class PairingStore(context: Context) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getToken(machineId: String): String? = prefs.getString(tokenKey(machineId), null)

    fun saveToken(machineId: String, token: String) {
        prefs.edit().putString(tokenKey(machineId), token).apply()
    }

    fun clearToken(machineId: String) {
        prefs.edit().remove(tokenKey(machineId)).apply()
    }

    fun getOrCreateDeviceId(): String {
        prefs.getString(DEVICE_ID_KEY, null)?.let { return it }
        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID_KEY, newId).apply()
        return newId
    }

    fun saveLastConnection(host: String, port: Int, displayName: String, machineId: String) {
        prefs.edit()
            .putString(LAST_HOST_KEY, host)
            .putInt(LAST_PORT_KEY, port)
            .putString(LAST_NAME_KEY, displayName)
            .putString(LAST_MACHINE_ID_KEY, machineId)
            .apply()
    }

    fun getLastConnection(): LastConnection? {
        val host = prefs.getString(LAST_HOST_KEY, null) ?: return null
        val port = prefs.getInt(LAST_PORT_KEY, -1)
        if (port <= 0) return null
        val displayName = prefs.getString(LAST_NAME_KEY, null) ?: host
        val machineId = prefs.getString(LAST_MACHINE_ID_KEY, null) ?: return null
        return LastConnection(host, port, displayName, machineId)
    }

    fun clearLastConnection() {
        prefs.edit().remove(LAST_HOST_KEY).remove(LAST_PORT_KEY).remove(LAST_NAME_KEY).remove(LAST_MACHINE_ID_KEY).apply()
    }

    private fun tokenKey(machineId: String) = "token_$machineId"
}
