"""SMTC multi-session detection + per-session control + WebSocket server +
PIN pairing + UDP discovery + system tray icon.
"""

import asyncio
import logging
import sys

from remote_media_server.discovery import DiscoveryResponder, get_local_ip
from remote_media_server.logging_config import setup_logging
from remote_media_server.media_session import MediaSessionWatcher
from remote_media_server.pairing import PairingManager
from remote_media_server.state import AppState
from remote_media_server.tray import TrayApp
from remote_media_server.websocket_server import WebSocketServer

logger = logging.getLogger(__name__)

WS_HOST = "0.0.0.0"
WS_PORT = 8787
UDP_PORT = 51999


async def main() -> None:
    setup_logging()
    loop = asyncio.get_running_loop()
    shutdown_event = asyncio.Event()

    state = AppState()
    pairing = PairingManager()

    def on_sessions_changed(sessions: list) -> None:
        state.sessions = sessions
        if not sessions:
            logger.info("IDLE: no hay ninguna sesion de reproduccion activa.")
        else:
            for s in sessions:
                play_state = "PLAYING" if s.is_playing else "PAUSED"
                logger.info("[%s] %s | %s - %s | app=%s", s.session_id, play_state, s.title, s.artist, s.app_id)
        loop.create_task(server.broadcast_sessions())

    watcher = MediaSessionWatcher(on_sessions_changed, loop)
    server = WebSocketServer(state, pairing, watcher, host=WS_HOST, port=WS_PORT)
    discovery = DiscoveryResponder(ws_port=WS_PORT, udp_port=UDP_PORT)

    def show_pin_from_tray_thread() -> None:
        loop.call_soon_threadsafe(_show_pin)

    def _show_pin() -> None:
        pin = pairing.generate_pin()
        ip_port = f"{get_local_ip()}:{WS_PORT}"
        logger.info("=" * 48)
        logger.info("CODIGO DE EMPAREJAMIENTO: %s (valido 5 minutos)", pin)
        logger.info("IP de esta PC: %s", ip_port)
        logger.info("=" * 48)
        tray.notify(f"PIN: {pin}\nIP: {ip_port}", "Control Remoto Multimedia")

    def quit_from_tray_thread() -> None:
        loop.call_soon_threadsafe(lambda: loop.create_task(_shutdown()))

    async def _shutdown() -> None:
        logger.info("Cerrando...")
        discovery.stop()
        await server.stop()
        shutdown_event.set()

    tray = TrayApp(on_show_pin=show_pin_from_tray_thread, on_quit=quit_from_tray_thread)

    logger.info("Iniciando monitor de sesiones multimedia (SMTC)...")
    await watcher.start()
    await server.start()
    await discovery.start()
    tray.start()
    logger.info("Listo. Icono en la bandeja del sistema. Presiona Ctrl+C para salir.")

    await shutdown_event.wait()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        print("\nSaliendo...")
        sys.exit(0)
