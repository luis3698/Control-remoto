"""Packaged-app entry point (used by the PyInstaller build).

Kept separate from remote_media_server/main.py's own __main__ guard so the
frozen executable has a script path where remote_media_server is reliably
importable as a package, regardless of PyInstaller's working directory.
"""

from remote_media_server.main import run

if __name__ == "__main__":
    run()
