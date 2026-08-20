# -*- mode: python ; coding: utf-8 -*-
import os

packaging_dir = os.path.dirname(os.path.abspath(SPEC))
pc_service_dir = os.path.dirname(packaging_dir)

a = Analysis(
    [os.path.join(pc_service_dir, "app_entry.py")],
    pathex=[pc_service_dir],
    binaries=[],
    datas=[
        (
            os.path.join(pc_service_dir, "remote_media_server", "assets", "tray_icon.png"),
            os.path.join("remote_media_server", "assets"),
        ),
    ],
    hiddenimports=[],
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=[],
    noarchive=False,
)
pyz = PYZ(a.pure, a.zipped_data)

exe = EXE(
    pyz,
    a.scripts,
    a.binaries,
    a.zipfiles,
    a.datas,
    [],
    name="ControlRemotoMultimedia",
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=False,
    console=False,
    disable_windowed_traceback=False,
    argv_emulation=False,
    target_arch=None,
    codesign_identity=None,
    entitlements_file=None,
    icon=os.path.join(packaging_dir, "app_icon.ico"),
)
