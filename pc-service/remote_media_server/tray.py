"""System tray icon: pairing, paired-device management, and a play/pause
shortcut.

pystray.Icon.run() blocks and drives its own native message loop, so it
gets its own daemon thread. Its menu callbacks fire on that thread, so
they only ever call back into plain functions supplied by main.py, which
are responsible for hopping back onto the asyncio loop themselves.
"""

import logging
import sys
import threading
from pathlib import Path

import pystray
from PIL import Image

logger = logging.getLogger(__name__)


def _assets_dir() -> Path:
    # PyInstaller (onefile) extracts bundled data under sys._MEIPASS at
    # runtime, mirroring the `datas` destination from build_exe.spec; in
    # dev mode it's just this file's own directory.
    meipass = getattr(sys, "_MEIPASS", None)
    if meipass is not None:
        return Path(meipass) / "remote_media_server" / "assets"
    return Path(__file__).parent / "assets"


def _make_icon_image() -> Image.Image:
    icon_path = _assets_dir() / "tray_icon.png"
    return Image.open(icon_path).convert("RGBA")


class TrayApp:
    def __init__(self, on_show_pin, on_toggle_play_pause, on_manage_devices, on_quit) -> None:
        self._on_show_pin = on_show_pin
        self._on_toggle_play_pause = on_toggle_play_pause
        self._on_manage_devices = on_manage_devices
        self._on_quit = on_quit
        self._icon = pystray.Icon(
            "RemoteMediaControl",
            _make_icon_image(),
            "Control Remoto Multimedia",
            menu=pystray.Menu(
                # default=True: fires on double-click (Windows) / direct
                # click on the icon itself, in addition to being a normal
                # entry in the right-click menu.
                pystray.MenuItem("Reproducir / Pausar", self._toggle_play_pause, default=True),
                pystray.MenuItem("Vincular nuevo dispositivo", self._show_pin),
                pystray.MenuItem("Dispositivos emparejados", self._manage_devices),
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

    def _toggle_play_pause(self, icon, item) -> None:
        self._on_toggle_play_pause()

    def _manage_devices(self, icon, item) -> None:
        self._on_manage_devices()

    def _quit(self, icon, item) -> None:
        self._on_quit()
        icon.stop()
