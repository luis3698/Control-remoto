"""Sends OS-level virtual multimedia key presses.

This is the only way commands reach the target app: we press the same
virtual keys a physical multimedia keyboard would, and let Windows route
them to whatever it considers the active media session. Nothing here talks
to a specific app or service directly.
"""

import logging

from pynput.keyboard import Controller, Key

logger = logging.getLogger(__name__)

_ACTION_TO_KEY = {
    "play_pause": Key.media_play_pause,
    "next": Key.media_next,
    "previous": Key.media_previous,
    "volume_up": Key.media_volume_up,
    "volume_down": Key.media_volume_down,
    "mute": Key.media_volume_mute,
}

_controller = Controller()


def send_media_key(action: str) -> bool:
    key = _ACTION_TO_KEY.get(action)
    if key is None:
        logger.warning("Acción de comando desconocida: %s", action)
        return False
    _controller.tap(key)
    logger.info("Tecla multimedia enviada: %s", action)
    return True
