package com.remotemedia.app.network

import kotlinx.serialization.Serializable

/** Mirrors the JSON message schema from pc-service/remote_media_server/protocol.py. */
object MessageType {
    const val SESSIONS = "sessions"
    const val PAIR_RESULT = "pair_result"
    const val COMMAND_ACK = "command_ack"
    const val ERROR = "error"
    const val AUTH = "auth"
    const val PAIR_REQUEST = "pair_request"
    const val COMMAND = "command"
    const val MOUSE_MOVE = "mouse_move"
    const val MOUSE_CLICK = "mouse_click"
    const val MOUSE_SCROLL = "mouse_scroll"
}

object ErrorCode {
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val INVALID_PIN = "INVALID_PIN"
    const val REVOKED = "REVOKED"
}

/** One active SMTC session on the PC (one per app/tab currently reporting playback). */
@Serializable
data class SessionInfo(
    val session_id: String,
    val app_id: String = "",
    val title: String = "",
    val artist: String = "",
    val is_playing: Boolean = false,
    val can_play_pause: Boolean = false,
    val can_next: Boolean = false,
    val can_previous: Boolean = false,
    val can_fast_forward: Boolean = false,
    val can_rewind: Boolean = false,
)

@Serializable
data class SessionsPayload(val sessions: List<SessionInfo> = emptyList())

@Serializable
data class PairResultPayload(
    val success: Boolean,
    val token: String? = null,
    val error: String? = null,
    val machine_id: String? = null,
)

@Serializable
data class ErrorPayload(
    val code: String,
    val message: String,
)
