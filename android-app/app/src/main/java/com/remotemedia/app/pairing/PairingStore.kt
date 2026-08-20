package com.remotemedia.app.pairing

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

private const val PREFS_NAME = "paired_pcs"
private const val DEVICE_ID_KEY = "device_id"

/** Per-PC pairing tokens and this device's stable id, encrypted at rest. */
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

    fun getOrCreateDeviceId(): String {
        prefs.getString(DEVICE_ID_KEY, null)?.let { return it }
        val newId = UUID.randomUUID().toString()
        prefs.edit().putString(DEVICE_ID_KEY, newId).apply()
        return newId
    }

    private fun tokenKey(host: String) = "token_$host"
}
