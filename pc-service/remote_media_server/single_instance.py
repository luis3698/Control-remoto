"""Windows named-mutex single-instance guard.

Two copies of the packaged app racing for port 8787 was observed to leave
BOTH copies dead (one hits the bind error, and in some timing windows the
"winner" itself never finishes starting up either) -- with a windowed
(console=False) build there is no visible symptom besides the tray icon
just not being there. A mutex check up front avoids the race entirely: the
second launch detects the first within milliseconds, before touching SMTC
or the network at all.

A named mutex (rather than a lock file) is used because the OS releases it
automatically when the owning process exits for any reason, including a
crash -- no stale-lock cleanup logic needed.
"""

import ctypes

_MUTEX_NAME = "Global\\ControlRemotoMultimedia_SingleInstance_7E1C9C3A4B7B4F2E"
_ERROR_ALREADY_EXISTS = 183

# Kept alive for the process lifetime: if this were a local variable it
# would still work (CreateMutexW's return is just an int handle, not
# something Python GC closes), but keeping it here documents that the
# handle is intentionally held open, not leaked.
_mutex_handle = None


def acquire_single_instance_lock() -> bool:
    """Returns True if this is the only running instance. Safe to call more
    than once (idempotent) but only meant to be called once at startup."""
    global _mutex_handle
    _mutex_handle = ctypes.windll.kernel32.CreateMutexW(None, False, _MUTEX_NAME)
    return ctypes.windll.kernel32.GetLastError() != _ERROR_ALREADY_EXISTS
