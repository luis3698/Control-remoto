"""LAN WebSocket server: pushes the active session list to authenticated
clients and routes incoming commands to either a specific SMTC session
(play/pause/next/previous/fast_forward/rewind) or the global key sender
(volume/mute, which aren't tied to any one session).

Every connection starts unauthenticated. It must send either an `auth`
message (a previously issued token) or a `pair_request` (PIN from the tray)
before anything else -- including session pushes and commands -- is sent
to or accepted from it.
"""

import asyncio
import json
import logging

import websockets

from remote_media_server import protocol
from remote_media_server.keysender import send_media_key
from remote_media_server.media_session import MediaSessionWatcher
from remote_media_server.mousesender import click_mouse, move_mouse, scroll_mouse
from remote_media_server.pairing import PairingManager
from remote_media_server.state import AppState

logger = logging.getLogger(__name__)


class WebSocketServer:
    def __init__(
        self,
        state: AppState,
        pairing: PairingManager,
        watcher: MediaSessionWatcher,
        host: str = "0.0.0.0",
        port: int = 8787,
    ) -> None:
        self._state = state
        self._pairing = pairing
        self._watcher = watcher
        self._host = host
        self._port = port
        self._server = None

    async def start(self) -> None:
        self._server = await websockets.serve(
            self._handle_connection,
            self._host,
            self._port,
            ping_interval=15,
            ping_timeout=10,
        )
        logger.info("Servidor WebSocket escuchando en %s:%s", self._host, self._port)

    async def stop(self) -> None:
        if self._server is not None:
            self._server.close()
            await self._server.wait_closed()

    async def broadcast_sessions(self) -> None:
        message = protocol.make_message(protocol.SESSIONS, self._state.sessions_dict())
        await self._broadcast(message)

    async def disconnect_token(self, token: str) -> None:
        """Kicks any live connection(s) authenticated with this token --
        used when a device is revoked from the tray's device manager."""
        targets = [ws for ws, tok in self._state.connections.items() if tok == token]
        for ws in targets:
            await self._send(ws, protocol.make_message(protocol.ERROR, {"code": protocol.ERR_REVOKED, "message": "Emparejamiento revocado"}))
            await ws.close()
            self._state.connections.pop(ws, None)

    async def _broadcast(self, message: dict) -> None:
        connections = self._state.authenticated_connections()
        if not connections:
            return
        data = json.dumps(message)
        results = await asyncio.gather(
            *(connection.send(data) for connection in connections),
            return_exceptions=True,
        )
        for connection, result in zip(connections, results):
            if isinstance(result, Exception):
                logger.debug("No se pudo enviar a un cliente (se limpiara): %s", result)
                self._state.connections.pop(connection, None)

    async def _send(self, websocket, message: dict) -> None:
        try:
            await websocket.send(json.dumps(message))
        except websockets.exceptions.ConnectionClosed:
            pass

    async def _handle_connection(self, websocket) -> None:
        self._state.connections[websocket] = None
        logger.info("Cliente conectado: %s", websocket.remote_address)
        try:
            async for raw in websocket:
                await self._handle_message(websocket, raw)
        except websockets.exceptions.ConnectionClosed:
            pass
        finally:
            self._state.connections.pop(websocket, None)
            logger.info("Cliente desconectado: %s", websocket.remote_address)

    async def _handle_message(self, websocket, raw: str) -> None:
        try:
            message = json.loads(raw)
        except json.JSONDecodeError:
            logger.warning("Mensaje no valido recibido (no es JSON)")
            return

        msg_type = message.get("type")
        msg_id = message.get("id")
        payload = message.get("payload") or {}

        if msg_type == protocol.AUTH:
            await self._handle_auth(websocket, payload)
            return

        if msg_type == protocol.PAIR_REQUEST:
            await self._handle_pair_request(websocket, payload)
            return

        if self._state.connections.get(websocket) is None:
            await self._send(
                websocket,
                protocol.make_message(
                    protocol.ERROR,
                    {"code": protocol.ERR_AUTH_REQUIRED, "message": "Autenticate primero (auth o pair_request)"},
                ),
            )
            return

        if msg_type == protocol.COMMAND:
            await self._handle_command(websocket, msg_id, payload)
        elif msg_type == protocol.MOUSE_MOVE:
            self._handle_mouse_move(payload)
        elif msg_type == protocol.MOUSE_CLICK:
            click_mouse(payload.get("button", "left"), payload.get("count", 1))
        elif msg_type == protocol.MOUSE_SCROLL:
            self._handle_mouse_scroll(payload)
        else:
            logger.warning("Tipo de mensaje no reconocido: %s", msg_type)

    async def _handle_auth(self, websocket, payload: dict) -> None:
        token = payload.get("token")
        device = self._pairing.validate_token(token) if token else None
        if device is None:
            await self._send(
                websocket,
                protocol.make_message(
                    protocol.ERROR,
                    {"code": protocol.ERR_AUTH_REQUIRED, "message": "Token invalido o ausente"},
                ),
            )
            return
        self._state.connections[websocket] = token
        logger.info("Cliente autenticado: %s", device.name)
        await self._send(websocket, protocol.make_message(protocol.SESSIONS, self._state.sessions_dict()))

    async def _handle_pair_request(self, websocket, payload: dict) -> None:
        pin = payload.get("pin", "")
        device_name = payload.get("device_name", "Dispositivo")
        device_id = payload.get("device_id", "")
        token = self._pairing.pair_with_pin(pin, device_name, device_id)
        if token is None:
            await self._send(
                websocket,
                protocol.make_message(protocol.PAIR_RESULT, {"success": False, "token": None, "error": protocol.ERR_INVALID_PIN}),
            )
            return
        self._state.connections[websocket] = token
        await self._send(
            websocket,
            protocol.make_message(
                protocol.PAIR_RESULT,
                {"success": True, "token": token, "error": None, "machine_id": self._pairing.machine_id},
            ),
        )
        await self._send(websocket, protocol.make_message(protocol.SESSIONS, self._state.sessions_dict()))

    async def _handle_command(self, websocket, msg_id, payload: dict) -> None:
        action = payload.get("action")
        session_id = payload.get("session_id")

        if action in protocol.SESSION_ACTIONS:
            success = bool(session_id) and await self._watcher.send_session_command(session_id, action)
        elif action in protocol.GLOBAL_ACTIONS:
            success = send_media_key(action)
        else:
            logger.warning("Accion de comando invalida: %s", action)
            success = False

        await self._send(websocket, protocol.make_message(protocol.COMMAND_ACK, {"success": success}, msg_id))

    def _handle_mouse_move(self, payload: dict) -> None:
        # No ack: this arrives at ~60Hz while dragging and nothing in the UI
        # needs per-move confirmation -- acking would just double the traffic.
        try:
            dx = int(payload.get("dx", 0))
            dy = int(payload.get("dy", 0))
        except (TypeError, ValueError):
            return
        move_mouse(dx, dy)

    def _handle_mouse_scroll(self, payload: dict) -> None:
        try:
            amount = int(payload.get("amount", 0))
        except (TypeError, ValueError):
            return
        scroll_mouse(amount)
