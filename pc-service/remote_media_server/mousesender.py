"""Sends OS-level relative mouse movement and left-click events.

Same idea as keysender.py, but for the mouse: this only ever moves the
cursor by a relative delta or clicks -- nothing app-specific, no reading of
screen content.
"""

import logging

from pynput.mouse import Button, Controller

logger = logging.getLogger(__name__)

_controller = Controller()

# Defensive bound against malformed/runaway input driving the OS cursor.
_MAX_DELTA = 500


def move_mouse(dx: int, dy: int) -> bool:
    dx = max(-_MAX_DELTA, min(_MAX_DELTA, int(dx)))
    dy = max(-_MAX_DELTA, min(_MAX_DELTA, int(dy)))
    _controller.move(dx, dy)
    return True


def click_mouse() -> bool:
    _controller.click(Button.left)
    logger.info("Clic de mouse enviado")
    return True
