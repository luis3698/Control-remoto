"""Minimal system tray icon: shows the pairing PIN and lets the user quit.

pystray.Icon.run() blocks and drives its own native message loop, so it
gets its own daemon thread. Its menu callbacks fire on that thread, so
they only ever call back into plain functions supplied by main.py, which
are responsible for hopping back onto the asyncio loop themselves.
"""

import logging
import threading

import pystray
from PIL import Image, ImageDraw

logger = logging.getLogger(__name__)


def _make_icon_image() -> Image.Image:
    image = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    draw = ImageDraw.Draw(image)
    draw.ellipse((4, 4, 60, 60), fill=(30, 30, 30, 255))
    draw.polygon([(24, 18), (24, 46), (48, 32)], fill=(255, 255, 255, 255))
    return image


class TrayApp:
    def __init__(self, on_show_pin, on_quit) -> None:
        self._on_show_pin = on_show_pin
        self._on_quit = on_quit
        self._icon = pystray.Icon(
            "RemoteMediaControl",
            _make_icon_image(),
            "Control Remoto Multimedia",
            menu=pystray.Menu(
                pystray.MenuItem("Mostrar codigo de emparejamiento", self._show_pin),
                pystray.MenuItem("Salir", self._quit),
            ),
        )
        self._thread = threading.Thread(target=self._icon.run, daemon=True)

    def start(self) -> None:
        self._thread.start()

    def stop(self) -> None:
        self._icon.stop()

    def notify(self, message: str, title: str) -> None:
        try:
            self._icon.notify(message, title)
        except Exception:
            logger.debug("El backend de bandeja no soporta notificaciones balloon", exc_info=True)

    def _show_pin(self, icon, item) -> None:
        self._on_show_pin()

    def _quit(self, icon, item) -> None:
        self._on_quit()
        icon.stop()
