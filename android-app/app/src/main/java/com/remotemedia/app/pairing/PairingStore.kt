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

data class LastConnection(val host: String, val port: Int, val displayName: String)

/** Per-PC pairing tokens, the last-connected PC, and this device's stable id, encrypted at rest. */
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

    fun getToken(host: String): String? = prefs.getString(tokenKey(host), null)

    fun saveToken(host: String, token: String) {
        prefs.edit().putString(tokenKey(host), token).apply()
    }

    fun clearToken(host: String) {
        prefs.edit().remove(tokenKey(host)).apply()
    }

    fun getOrCreateDeviceId(): String {
        prefs.getString(DEVICE_ID_KEY, null)?.let { return it }
        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID_KEY, newId).apply()
        return newId
    }

    fun saveLastConnection(host: String, port: Int, displayName: String) {
        prefs.edit()
            .putString(LAST_HOST_KEY, host)
            .putInt(LAST_PORT_KEY, port)
            .putString(LAST_NAME_KEY, displayName)
            .apply()
    }

    fun getLastConnection(): LastConnection? {
        val host = prefs.getString(LAST_HOST_KEY, null) ?: return null
        val port = prefs.getInt(LAST_PORT_KEY, -1)
        if (port <= 0) return null
        val displayName = prefs.getString(LAST_NAME_KEY, null) ?: host
        return LastConnection(host, port, displayName)
    }

    fun clearLastConnection() {
        prefs.edit().remove(LAST_HOST_KEY).remove(LAST_PORT_KEY).remove(LAST_NAME_KEY).apply()
    }

    private fun tokenKey(host: String) = "token_$host"
}
