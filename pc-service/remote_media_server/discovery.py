"""UDP broadcast discovery: replies to a REMOTE_MEDIA_DISCOVER broadcast
with this PC's hostname/IP/WebSocket port, so the phone can find it
without the user typing an IP address.
"""

import asyncio
import json
import logging
import socket

logger = logging.getLogger(__name__)

DISCOVER_MSG = "REMOTE_MEDIA_DISCOVER"
ANNOUNCE_MSG = "REMOTE_MEDIA_ANNOUNCE"
PROTOCOL_VERSION = 1
SERVICE_NAME = "RemoteMediaControl"
APP_VERSION = "1.0.0"
DEFAULT_UDP_PORT = 51999


def get_local_ip() -> str:
    """Best-effort LAN IP: opens a UDP 'connection' (no packet sent for
    UDP) to a public address just to see which local interface routing
    would pick, then reads that interface's address back."""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        sock.connect(("8.8.8.8", 80))
        return sock.getsockname()[0]
    except OSError:
        return "127.0.0.1"
    finally:
        sock.close()


class _DiscoveryProtocol(asyncio.DatagramProtocol):
    def __init__(self, ws_port: int, machine_id: str) -> None:
        self._ws_port = ws_port
        self._machine_id = machine_id
        self._transport: asyncio.DatagramTransport | None = None

    def connection_made(self, transport: asyncio.BaseTransport) -> None:
        self._transport = transport  # type: ignore[assignment]

    def datagram_received(self, data: bytes, addr) -> None:
        try:
            message = json.loads(data.decode("utf-8"))
        except (UnicodeDecodeError, json.JSONDecodeError):
            return
        if message.get("msg") != DISCOVER_MSG or message.get("version") != PROTOCOL_VERSION:
            return
        reply = {
            "msg": ANNOUNCE_MSG,
            "version": PROTOCOL_VERSION,
            "hostname": socket.gethostname(),
            "ip": get_local_ip(),
            "ws_port": self._ws_port,
            "machine_id": self._machine_id,
            "service_name": SERVICE_NAME,
            "app_version": APP_VERSION,
        }
        assert self._transport is not None
        self._transport.sendto(json.dumps(reply).encode("utf-8"), addr)
        logger.info("Respondi a solicitud de descubrimiento de %s", addr)


class DiscoveryResponder:
    def __init__(self, ws_port: int, machine_id: str, udp_port: int = DEFAULT_UDP_PORT) -> None:
        self._ws_port = ws_port
        self._machine_id = machine_id
        self._udp_port = udp_port
        self._transport: asyncio.DatagramTransport | None = None

    async def start(self) -> None:
        loop = asyncio.get_running_loop()
        self._transport, _ = await loop.create_datagram_endpoint(
            lambda: _DiscoveryProtocol(self._ws_port, self._machine_id),
            local_addr=("0.0.0.0", self._udp_port),
        )
        logger.info("Descubrimiento UDP escuchando en puerto %s", self._udp_port)

    def stop(self) -> None:
        if self._transport is not None:
            self._transport.close()
            self._transport = None
