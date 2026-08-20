"""Throwaway manual test client for exercising the WebSocket server.

Prints every message pushed by the PC service and lets you type a command
action to send. Usage:

    python tests/manual_ws_client.py [ws://host:port]

Type one of: play_pause, next, previous, volume_up, volume_down, mute
Type "quit" to exit.
"""

import asyncio
import json
import sys

import websockets

DEFAULT_URI = "ws://localhost:8787"


async def listen(websocket) -> None:
    async for raw in websocket:
        message = json.loads(raw)
        print(f"\n<< {message}")
        print("> ", end="", flush=True)


async def send_loop(websocket) -> None:
    loop = asyncio.get_running_loop()
    counter = 0
    while True:
        line = await loop.run_in_executor(None, input, "> ")
        line = line.strip()
        if line in ("quit", "exit"):
            break
        if not line:
            continue
        counter += 1
        message = {"type": "command", "id": f"cmd-{counter}", "payload": {"action": line}}
        await websocket.send(json.dumps(message))


async def main() -> None:
    uri = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_URI
    print(f"Conectando a {uri} ...")
    async with websockets.connect(uri) as websocket:
        print("Conectado. Comandos: play_pause, next, previous, volume_up, volume_down, mute. 'quit' para salir.")
        listener = asyncio.create_task(listen(websocket))
        try:
            await send_loop(websocket)
        finally:
            listener.cancel()


if __name__ == "__main__":
    asyncio.run(main())
