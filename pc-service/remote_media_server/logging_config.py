import logging
import os
import sys
from logging.handlers import RotatingFileHandler
from pathlib import Path


def _log_dir() -> Path:
    appdata = os.getenv("APPDATA")
    base = Path(appdata) if appdata else Path.home() / "AppData" / "Roaming"
    return base / "RemoteMediaControl"


def setup_logging(level: int = logging.INFO) -> None:
    log_dir = _log_dir()
    log_dir.mkdir(parents=True, exist_ok=True)

    handlers: list[logging.Handler] = [
        RotatingFileHandler(log_dir / "service.log", maxBytes=1_000_000, backupCount=3, encoding="utf-8"),
    ]
    # sys.stderr is None in a windowed (console=False) frozen build -- only
    # attach a console handler when there's an actual stream to write to,
    # otherwise the first log call crashes the app.
    if sys.stderr is not None:
        handlers.append(logging.StreamHandler())

    logging.basicConfig(
        level=level,
        format="%(asctime)s [%(levelname)s] %(message)s",
        datefmt="%H:%M:%S",
        handlers=handlers,
    )
