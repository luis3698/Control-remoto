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


_MAX_SCROLL = 20

_BUTTONS = {"left": Button.left, "right": Button.right}


def move_mouse(dx: int, dy: int) -> bool:
    dx = max(-_MAX_DELTA, min(_MAX_DELTA, int(dx)))
    dy = max(-_MAX_DELTA, min(_MAX_DELTA, int(dy)))
    _controller.move(dx, dy)
    return True


def click_mouse(button: str = "left", count: int = 1) -> bool:
    btn = _BUTTONS.get(button)
    if btn is None:
        return False
    # pynput's count sends real paired down/up events (twice for a double-
    # click) so the OS recognizes it exactly like a physical double-click,
    # rather than us guessing at timing between two separate single clicks.
    _controller.click(btn, max(1, min(2, int(count))))
    logger.info("Clic de mouse enviado (%s x%s)", button, count)
    return True


def scroll_mouse(amount: int) -> bool:
    amount = max(-_MAX_SCROLL, min(_MAX_SCROLL, int(amount)))
    if amount == 0:
        return False
    _controller.scroll(0, amount)
    return True
