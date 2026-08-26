"""SMTC multi-session detection + per-session control + WebSocket server +
PIN pairing + UDP discovery + system tray icon.
"""

import asyncio
import logging
import sys

from remote_media_server.devices_window import show_devices_window
from remote_media_server.discovery import DiscoveryResponder, get_local_ip
from remote_media_server.error_window import show_error_dialog
from remote_media_server.logging_config import setup_logging
from remote_media_server.media_session import MediaSessionWatcher
from remote_media_server.pairing import PairingManager
from remote_media_server.qr_window import show_pairing_qr
from remote_media_server.single_instance import acquire_single_instance_lock
from remote_media_server.state import AppState
from remote_media_server.tray import TrayApp
from remote_media_server.websocket_server import WebSocketServer

logger = logging.getLogger(__name__)

WS_HOST = "0.0.0.0"
WS_PORT = 8787
UDP_PORT = 51999


async def main() -> None:
    setup_logging()

    if not acquire_single_instance_lock():
        # Two copies racing for port 8787 was observed to leave both dead
        # instead of just this second one -- catching it here, before SMTC
        # or the network are touched at all, avoids that race entirely.
        logger.warning("Ya hay una instancia en ejecucion; cerrando esta copia.")
        show_error_dialog(
            "Control Remoto Multimedia ya se esta ejecutando.\n\n"
            "Busca el icono en la bandeja del sistema, junto al reloj.",
            title="Ya esta en ejecucion",
        )
        return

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
    discovery = DiscoveryResponder(ws_port=WS_PORT, machine_id=pairing.machine_id, udp_port=UDP_PORT)

    def show_pin_from_tray_thread() -> None:
        loop.call_soon_threadsafe(_show_pin)

    def _show_pin() -> None:
        pin = pairing.generate_pin()
        ip = get_local_ip()
        ip_port = f"{ip}:{WS_PORT}"
        logger.info("=" * 48)
        logger.info("CODIGO DE EMPAREJAMIENTO: %s (valido 5 minutos)", pin)
        logger.info("IP de esta PC: %s", ip_port)
        logger.info("=" * 48)
        tray.notify(f"PIN: {pin}\nIP: {ip_port}", "Control Remoto Multimedia")
        show_pairing_qr(ip, WS_PORT, pin, pairing.machine_id)

    def toggle_play_pause_from_tray_thread() -> None:
        loop.call_soon_threadsafe(_toggle_play_pause)

    def _toggle_play_pause() -> None:
        # Prefer a session that's actually playing over just the first one
        # ever tracked -- otherwise double-click could toggle a paused
        # Spotify sitting in the background instead of the video the user
        # is actually watching right now.
        session_id = next((s.session_id for s in state.sessions if s.is_playing), None)
        if session_id is None:
            session_id = state.sessions[0].session_id if state.sessions else None
        if session_id is None:
            logger.info("Doble clic en bandeja: no hay ninguna sesion activa")
            return
        loop.create_task(watcher.send_session_command(session_id, "play_pause"))

    def manage_devices_from_tray_thread() -> None:
        def revoke(token: str) -> None:
            loop.call_soon_threadsafe(lambda: loop.create_task(_revoke(token)))

        show_devices_window(pairing.list_devices, revoke)

    async def _revoke(token: str) -> None:
        pairing.revoke(token)
        await server.disconnect_token(token)

    def quit_from_tray_thread() -> None:
        loop.call_soon_threadsafe(lambda: loop.create_task(_shutdown()))

    async def _shutdown() -> None:
        logger.info("Cerrando...")
        discovery.stop()
        await server.stop()
        shutdown_event.set()

    tray = TrayApp(
        on_show_pin=show_pin_from_tray_thread,
        on_toggle_play_pause=toggle_play_pause_from_tray_thread,
        on_manage_devices=manage_devices_from_tray_thread,
        on_quit=quit_from_tray_thread,
    )

    logger.info("Iniciando monitor de sesiones multimedia (SMTC)...")
    await watcher.start()
    try:
        await server.start()
        await discovery.start()
    except OSError as e:
        logger.error("No se pudo iniciar el servidor en el puerto %s: %s", WS_PORT, e)
        show_error_dialog(
            f"No se pudo iniciar en el puerto {WS_PORT}.\n\n"
            "¿Ya hay otra instancia de Control Remoto Multimedia corriendo? "
            "Ciérrala desde la bandeja del sistema e intenta de nuevo.",
        )
        return
    tray.start()
    logger.info("Listo. Icono en la bandeja del sistema. Presiona Ctrl+C para salir.")

    await shutdown_event.wait()


def run() -> None:
    """Shared entry point for both dev mode (this file's __main__ guard)
    and the packaged app_entry.py -- makes sure a crash is never silent.
    A packaged (console=False) build has nowhere to print a traceback to,
    so without this, any unhandled exception would just vanish."""
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass
    except Exception:
        logger.exception("Fallo no controlado, el servicio se esta cerrando")
        show_error_dialog(
            "Control Remoto Multimedia se cerro por un error inesperado.\n\n"
            "Revisa el registro en %APPDATA%\\RemoteMediaControl\\service.log para mas detalles.",
        )


if __name__ == "__main__":
    run()
    sys.exit(0)
