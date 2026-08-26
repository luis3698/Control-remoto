package com.remotemedia.app.discovery

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException

private const val DISCOVER_PORT = 51999
private const val PROTOCOL_VERSION = 1
private const val DISCOVER_MSG = "REMOTE_MEDIA_DISCOVER"
private const val ANNOUNCE_MSG = "REMOTE_MEDIA_ANNOUNCE"

/** Mirrors the UDP discovery protocol from pc-service/remote_media_server/discovery.py. */
class UdpDiscoveryClient(private val context: Context, private val clientId: String) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun discover(timeoutMs: Long = 2500): List<DiscoveredPc> = withContext(Dispatchers.IO) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val multicastLock = wifiManager.createMulticastLock("remote_media_discovery").apply {
            setReferenceCounted(true)
            acquire()
        }
        val found = linkedMapOf<String, DiscoveredPc>()
        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 300

                val requestBytes = """{"msg":"$DISCOVER_MSG","version":$PROTOCOL_VERSION,"client_id":"$clientId"}"""
                    .toByteArray()
                socket.send(DatagramPacket(requestBytes, requestBytes.size, InetAddress.getByName("255.255.255.255"), DISCOVER_PORT))

                val buffer = ByteArray(4096)
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline) {
                    val reply = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(reply)
                    } catch (timeout: SocketTimeoutException) {
                        continue
                    }
                    parseAnnounce(String(reply.data, 0, reply.length))?.let { pc -> found[pc.ip] = pc }
                }
            }
        } finally {
            multicastLock.release()
        }
        found.values.toList()
    }

    private fun parseAnnounce(text: String): DiscoveredPc? {
        return try {
            val obj = json.parseToJsonElement(text).jsonObject
            if (obj["msg"]?.jsonPrimitive?.content != ANNOUNCE_MSG) return null
            if (obj["version"]?.jsonPrimitive?.int != PROTOCOL_VERSION) return null
            DiscoveredPc(
                hostname = obj["hostname"]?.jsonPrimitive?.content ?: return null,
                ip = obj["ip"]?.jsonPrimitive?.content ?: return null,
                wsPort = obj["ws_port"]?.jsonPrimitive?.int ?: return null,
                // Falls back to "" against an older PC build that doesn't send
                // this yet -- selecting that entry just falls through to the
                // normal PIN flow instead of crashing the discovery parse.
                machineId = obj["machine_id"]?.jsonPrimitive?.content ?: "",
            )
        } catch (e: Exception) {
            null
        }
    }
}
