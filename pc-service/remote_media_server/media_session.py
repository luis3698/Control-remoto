"""Watches Windows' System Media Transport Controls (SMTC) for ALL active
sessions -- not just the OS's notion of "the current one" -- so a phone can
list every active player and choose which one to control, and issues
per-session transport commands.

SMTC is the same OS-level surface that powers Windows' own "Now Playing"
flyout and lock-screen media controls: any app or browser tab that reports
playback (VLC, Spotify, or a Netflix/HBO/Paramount+ app or tab) shows up
here automatically. We only ever read title/artist/app id/playback state
from it -- never anything about the user's account on those services.
"""

import asyncio
import logging
import uuid
from dataclasses import dataclass
from typing import Callable, Optional

from winsdk.windows.media.control import (
    GlobalSystemMediaTransportControlsSession as MediaSession,
    GlobalSystemMediaTransportControlsSessionManager as MediaManager,
    GlobalSystemMediaTransportControlsSessionPlaybackStatus as PlaybackStatus,
)

logger = logging.getLogger(__name__)

DEBOUNCE_SECONDS = 0.15

# Actions backed directly by a specific SMTC session's own transport
# controls (as opposed to volume, which is a global OS concept sent via
# keysender.py instead).
SESSION_ACTIONS = {"play_pause", "next", "previous", "fast_forward", "rewind"}


@dataclass
class SessionInfo:
    session_id: str
    app_id: str = ""
    title: str = ""
    artist: str = ""
    is_playing: bool = False
    can_play_pause: bool = False
    can_next: bool = False
    can_previous: bool = False
    can_fast_forward: bool = False
    can_rewind: bool = False


class _TrackedSession:
    def __init__(self, session_id: str, session: MediaSession) -> None:
        self.session_id = session_id
        self.session = session
        self.playback_token = None
        self.properties_token = None


class MediaSessionWatcher:
    def __init__(
        self,
        on_change: Callable[[list], None],
        loop: asyncio.AbstractEventLoop,
    ) -> None:
        self._on_change = on_change
        self._loop = loop
        self._manager: Optional[MediaManager] = None
        self._tracked: dict[str, _TrackedSession] = {}
        self._debounce_handle: Optional[asyncio.TimerHandle] = None
        # Must keep a strong reference to the manager-level event token, same
        # as the per-session tokens in _TrackedSession -- otherwise pywinrt's
        # underlying delegate can be garbage collected and the event quietly
        # stops firing after a GC cycle, with no error anywhere.
        self._sessions_changed_token = None

    async def start(self) -> None:
        self._manager = await MediaManager.request_async()
        self._sessions_changed_token = self._manager.add_sessions_changed(self._on_sessions_changed)
        self._sync_sessions()

    def _on_sessions_changed(self, sender, args) -> None:
        self._loop.call_soon_threadsafe(self._sync_sessions)

    def _sync_sessions(self) -> None:
        if self._manager is None:
            return
        native_sessions = list(self._manager.get_sessions())

        # WinRT session objects returned by separate get_sessions() calls
        # compare equal (==) when they wrap the same underlying COM
        # session, even though their Python object identity/id() differs --
        # so we match by equality rather than assuming identity is stable.
        matched_ids = set()
        for native in native_sessions:
            existing_id = next(
                (sid for sid, tracked in self._tracked.items() if tracked.session == native),
                None,
            )
            if existing_id is not None:
                matched_ids.add(existing_id)
                continue
            session_id = uuid.uuid4().hex[:12]
            tracked = _TrackedSession(session_id, native)
            tracked.playback_token = native.add_playback_info_changed(self._make_event_handler(session_id))
            tracked.properties_token = native.add_media_properties_changed(self._make_event_handler(session_id))
            self._tracked[session_id] = tracked
            matched_ids.add(session_id)

        for session_id in [sid for sid in self._tracked if sid not in matched_ids]:
            self._detach(self._tracked.pop(session_id))

        self._schedule_refresh()

    def _make_event_handler(self, session_id: str):
        def handler(sender, args) -> None:
            self._loop.call_soon_threadsafe(self._schedule_refresh)

        return handler

    def _detach(self, tracked: _TrackedSession) -> None:
        try:
            if tracked.playback_token is not None:
                tracked.session.remove_playback_info_changed(tracked.playback_token)
            if tracked.properties_token is not None:
                tracked.session.remove_media_properties_changed(tracked.properties_token)
        except Exception:
            logger.debug("Error al desvincular una sesion (probablemente ya cerrada)", exc_info=True)

    def _schedule_refresh(self) -> None:
        if self._debounce_handle is not None:
            self._debounce_handle.cancel()
        self._debounce_handle = self._loop.call_later(
            DEBOUNCE_SECONDS,
            lambda: self._loop.create_task(self._refresh_all()),
        )

    async def _refresh_all(self) -> None:
        results = []
        for session_id, tracked in list(self._tracked.items()):
            info = await self._read_session_info(session_id, tracked.session)
            if info is not None:
                results.append(info)
        self._on_change(results)

    async def _read_session_info(self, session_id: str, session: MediaSession) -> Optional[SessionInfo]:
        try:
            props = await session.try_get_media_properties_async()
            playback_info = session.get_playback_info()
            controls = playback_info.controls
            return SessionInfo(
                session_id=session_id,
                app_id=session.source_app_user_model_id or "",
                title=props.title or "",
                artist=props.artist or "",
                is_playing=playback_info.playback_status == PlaybackStatus.PLAYING,
                can_play_pause=bool(controls.is_play_pause_toggle_enabled),
                can_next=bool(controls.is_next_enabled),
                can_previous=bool(controls.is_previous_enabled),
                can_fast_forward=bool(controls.is_fast_forward_enabled),
                can_rewind=bool(controls.is_rewind_enabled),
            )
        except Exception:
            logger.debug("No se pudieron leer propiedades de una sesion (probablemente cerrandose)", exc_info=True)
            return None

    def first_session_id(self) -> Optional[str]:
        """The most recently synced session, if any -- used by tray/widget
        shortcuts that act on "whatever is playing" without a session_id."""
        return next(iter(self._tracked), None)

    async def send_session_command(self, session_id: str, action: str) -> bool:
        tracked = self._tracked.get(session_id)
        if tracked is None or action not in SESSION_ACTIONS:
            return False
        session = tracked.session
        try:
            if action == "play_pause":
                await session.try_toggle_play_pause_async()
            elif action == "next":
                await session.try_skip_next_async()
            elif action == "previous":
                await session.try_skip_previous_async()
            elif action == "fast_forward":
                await session.try_fast_forward_async()
            elif action == "rewind":
                await session.try_rewind_async()
            return True
        except Exception:
            logger.exception("Error al enviar el comando '%s' a la sesion %s", action, session_id)
            return False
