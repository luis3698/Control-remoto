"""PIN-based pairing and persistent per-device tokens.

Storage: %APPDATA%\\RemoteMediaControl\\paired_devices.json
"""

import json
import logging
import os
import secrets
import string
import time
from dataclasses import asdict, dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Optional

logger = logging.getLogger(__name__)

PIN_TTL_SECONDS = 5 * 60
PIN_LENGTH = 6


def default_storage_path() -> Path:
    appdata = os.getenv("APPDATA")
    base = Path(appdata) if appdata else Path.home() / "AppData" / "Roaming"
    return base / "RemoteMediaControl" / "paired_devices.json"


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


@dataclass
class PairedDevice:
    token: str
    name: str
    device_id: str
    paired_at: str
    last_seen: str


class PairingManager:
    def __init__(self, storage_path: Optional[Path] = None) -> None:
        self._storage_path = storage_path or default_storage_path()
        self._devices: dict[str, PairedDevice] = {}
        self._pending_pin: Optional[str] = None
        self._pending_pin_expires: float = 0.0
        self._load()

    def _load(self) -> None:
        if not self._storage_path.exists():
            return
        try:
            data = json.loads(self._storage_path.read_text(encoding="utf-8"))
            for entry in data.get("devices", []):
                device = PairedDevice(**entry)
                self._devices[device.token] = device
        except Exception:
            logger.exception("No se pudo leer paired_devices.json, se ignora")

    def _save(self) -> None:
        self._storage_path.parent.mkdir(parents=True, exist_ok=True)
        data = {"devices": [asdict(d) for d in self._devices.values()]}
        self._storage_path.write_text(json.dumps(data, indent=2), encoding="utf-8")

    def generate_pin(self) -> str:
        pin = "".join(secrets.choice(string.digits) for _ in range(PIN_LENGTH))
        self._pending_pin = pin
        self._pending_pin_expires = time.time() + PIN_TTL_SECONDS
        logger.info("PIN de emparejamiento generado (expira en %ds)", PIN_TTL_SECONDS)
        return pin

    def validate_token(self, token: str) -> Optional[PairedDevice]:
        device = self._devices.get(token)
        if device is None:
            return None
        device.last_seen = _now_iso()
        self._save()
        return device

    def pair_with_pin(self, pin: str, device_name: str, device_id: str) -> Optional[str]:
        if self._pending_pin is None or time.time() > self._pending_pin_expires:
            return None
        if not secrets.compare_digest(pin, self._pending_pin):
            return None
        token = secrets.token_urlsafe(32)
        now = _now_iso()
        self._devices[token] = PairedDevice(
            token=token, name=device_name, device_id=device_id, paired_at=now, last_seen=now
        )
        self._pending_pin = None
        self._save()
        logger.info("Dispositivo emparejado: %s", device_name)
        return token

    def list_devices(self) -> list[PairedDevice]:
        return sorted(self._devices.values(), key=lambda d: d.last_seen, reverse=True)

    def revoke(self, token: str) -> bool:
        if token not in self._devices:
            return False
        name = self._devices[token].name
        del self._devices[token]
        self._save()
        logger.info("Dispositivo revocado: %s", name)
        return True
