package com.remotemedia.app.pairing

import kotlinx.serialization.Serializable

/** Mirrors the JSON the PC's tray "Vincular nuevo dispositivo" QR encodes
 * (see pc-service/remote_media_server/qr_window.py:build_pairing_payload). */
@Serializable
data class QrPairingPayload(val ip: String, val port: Int, val pin: String, val machine_id: String = "")
