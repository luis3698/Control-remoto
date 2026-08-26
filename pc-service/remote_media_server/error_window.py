"""Shows a small blocking error dialog.

Unlike qr_window.py / devices_window.py (which are fire-and-forget on
their own thread, so they never hold up the tray or the asyncio loop),
this one runs synchronously on the calling thread on purpose: it's only
ever shown right before the app exits, so we want the process to actually
wait for the user to see and dismiss it rather than vanishing instantly.

(ctypes' MessageBoxW was tried first here since it needs no extra window
setup, but it did not reliably render/block in practice; Tkinter is the
same toolkit already proven to work for the QR and devices windows, so it
gets used here too for consistency.)
"""

import logging

logger = logging.getLogger(__name__)


def show_error_dialog(text: str, title: str = "Control Remoto Multimedia") -> None:
    try:
        import tkinter as tk

        root = tk.Tk()
        root.title(title)
        root.attributes("-topmost", True)
        root.lift()
        root.focus_force()
        root.resizable(False, False)

        tk.Label(root, text=text, justify="left", padx=20, pady=16, wraplength=360).pack()
        tk.Button(root, text="Aceptar", command=root.destroy, width=12).pack(pady=(0, 16))

        root.eval("tk::PlaceWindow . center")
        root.mainloop()
    except Exception:
        logger.exception("No se pudo mostrar el dialogo de error")
