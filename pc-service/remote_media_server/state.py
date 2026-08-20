"""Shared in-memory state: current session list and connected clients."""

from dataclasses import asdict


class AppState:
    def __init__(self) -> None:
        self.sessions: list = []  # list[SessionInfo]
        # websocket -> auth token, or None while not yet authenticated
        self.connections: dict = {}

    def sessions_dict(self) -> dict:
        return {"sessions": [asdict(s) for s in self.sessions]}

    def authenticated_connections(self) -> list:
        return [ws for ws, token in self.connections.items() if token is not None]
