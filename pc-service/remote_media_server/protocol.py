"""JSON message schema shared between the PC service and clients.

Envelope: {"type": str, "id": str | None, "payload": {...}}
"""

from typing import Optional

# PC -> client
SESSIONS = "sessions"
PAIR_RESULT = "pair_result"
COMMAND_ACK = "command_ack"
ERROR = "error"

# client -> PC
AUTH = "auth"
PAIR_REQUEST = "pair_request"
COMMAND = "command"
# Separate from COMMAND: these carry numeric deltas sent frequently while
# dragging, not a discrete action string.
MOUSE_MOVE = "mouse_move"
MOUSE_CLICK = "mouse_click"
MOUSE_SCROLL = "mouse_scroll"

# Actions targeting a specific session (payload must include session_id)
SESSION_ACTIONS = {"play_pause", "next", "previous", "fast_forward", "rewind"}
# Global actions, not tied to any one session
GLOBAL_ACTIONS = {"volume_up", "volume_down", "mute"}
VALID_ACTIONS = SESSION_ACTIONS | GLOBAL_ACTIONS

ERR_AUTH_REQUIRED = "AUTH_REQUIRED"
ERR_INVALID_PIN = "INVALID_PIN"
ERR_REVOKED = "REVOKED"


def make_message(msg_type: str, payload: dict, msg_id: Optional[str] = None) -> dict:
    return {"type": msg_type, "id": msg_id, "payload": payload}
