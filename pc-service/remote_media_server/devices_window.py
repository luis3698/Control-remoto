"""Shows a small window listing paired devices with a "Revocar" button
each, so the user can remove a device's access without reinstalling
anything.

Runs its own Tk mainloop on a dedicated thread, same pattern as
qr_window.py. The actual revoke logic lives on the asyncio loop (passed in
as a callback by main.py) -- this module only ever reads the device list
and triggers that callback, it never mutates PairingManager state itself.
"""

import logging
import threading

logger = logging.getLogger(__name__)

_lock = threading.Lock()
_window_open = False


def show_devices_window(list_devices_fn, revoke_fn) -> None:
    global _window_open
    with _lock:
        if _window_open:
            logger.info("La ventana de dispositivos ya esta abierta")
            return
        _window_open = True
    threading.Thread(target=_run_window, args=(list_devices_fn, revoke_fn), daemon=True).start()


def _run_window(list_devices_fn, revoke_fn) -> None:
    global _window_open
    try:
        import tkinter as tk

        root = tk.Tk()
        root.title("Dispositivos emparejados")
        root.geometry("380x320")
        root.attributes("-topmost", True)
        root.lift()
        root.focus_force()

        container = tk.Frame(root)
        container.pack(fill="both", expand=True, padx=12, pady=12)

        def refresh() -> None:
            for child in list(container.winfo_children()):
                child.destroy()
            devices = list_devices_fn()
            if not devices:
                tk.Label(container, text="Ningun dispositivo emparejado todavia.").pack(pady=20)
                return
            for device in devices:
                row = tk.Frame(container)
                row.pack(fill="x", pady=4)
                tk.Label(row, text=device.name, font=("Segoe UI", 10, "bold"), anchor="w").pack(
                    side="left", fill="x", expand=True
                )
                tk.Button(
                    row,
                    text="Revocar",
                    command=lambda t=device.token: (revoke_fn(t), root.after(200, refresh)),
                ).pack(side="right")

        refresh()
        root.mainloop()
    except Exception:
        logger.exception("No se pudo mostrar la ventana de dispositivos emparejados")
    finally:
        with _lock:
            _window_open = False
