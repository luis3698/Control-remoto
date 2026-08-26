"""Shows a QR code encoding this PC's pairing info (IP, port, PIN) in a
small standalone window, so the phone can scan it instead of typing
anything by hand.

Runs its own Tk mainloop on a dedicated thread each time it's invoked --
Tkinter owns that thread completely, so it never blocks (or gets blocked
by) the asyncio event loop or the pystray tray thread.
"""

import json
import logging
import threading

import qrcode

logger = logging.getLogger(__name__)

_lock = threading.Lock()
_window_open = False


def build_pairing_payload(ip: str, port: int, pin: str, machine_id: str) -> str:
    return json.dumps({"ip": ip, "port": port, "pin": pin, "machine_id": machine_id})


def show_pairing_qr(ip: str, port: int, pin: str, machine_id: str) -> None:
    global _window_open
    with _lock:
        if _window_open:
            logger.info("La ventana de codigo QR ya esta abierta")
            return
        _window_open = True
    threading.Thread(target=_run_window, args=(ip, port, pin, machine_id), daemon=True).start()


def _run_window(ip: str, port: int, pin: str, machine_id: str) -> None:
    global _window_open
    try:
        import tkinter as tk

        from PIL import ImageTk

        payload = build_pairing_payload(ip, port, pin, machine_id)
        qr_image = qrcode.make(payload, box_size=8, border=2)

        root = tk.Tk()
        root.title("Vincular dispositivo")
        root.resizable(False, False)
        root.attributes("-topmost", True)
        # -topmost alone doesn't reliably steal focus from whatever window
        # currently has it on Windows -- lift() + focus_force() do.
        root.lift()
        root.focus_force()

        photo = ImageTk.PhotoImage(qr_image, master=root)
        image_label = tk.Label(root, image=photo)
        image_label.image = photo  # keep a reference, else Tk garbage-collects it
        image_label.pack(padx=20, pady=(20, 8))

        tk.Label(root, text="Escanea este codigo desde la app Android", font=("Segoe UI", 10)).pack()
        tk.Label(root, text=f"IP: {ip}:{port}   PIN: {pin}", font=("Segoe UI", 10, "bold")).pack(pady=(4, 4))
        tk.Label(root, text="Valido por 5 minutos", font=("Segoe UI", 8), fg="#666666").pack(pady=(0, 16))

        root.eval("tk::PlaceWindow . center")
        root.mainloop()
    except Exception:
        logger.exception("No se pudo mostrar la ventana de codigo QR")
    finally:
        with _lock:
            _window_open = False
