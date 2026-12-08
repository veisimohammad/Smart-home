#!/usr/bin/env python3
"""
Smart Home Pro — Dedicated Local-Network Test WebSocket Server
Compatible with Raspberry Pi 3 Model B and Raspberry Pi 3 Model B+.

IMPORTANT SECURITY NOTICE:
- Authentication is intentionally disabled for this dedicated local-network test mode.
- Run ONLY on an isolated, trusted local network.
- Do NOT expose port 8765 to the public internet or configure port forwarding.

HARDWARE SAFETY NOTICE:
- Raspberry Pi GPIO uses 3.3V logic ONLY. Never connect 5V signals or mains voltage directly.
- Hardware output control is DISABLED by default (ENABLE_GPIO_OUTPUT = False) for initial
  software-only testing.
"""

from __future__ import annotations

import asyncio
import json
import logging
from datetime import datetime, timezone
from typing import Dict, Set

import websockets
from websockets.server import WebSocketServerProtocol

HOST = "192.168.1.100"
PORT = 8765
WS_PATH = "/ws"

# Keep False during initial software-only testing.
ENABLE_GPIO_OUTPUT = False

# BCM GPIO pins compatible with both Raspberry Pi 3 Model B and Raspberry Pi 3 Model B+
CHANNEL_TO_BCM_PIN: Dict[int, int] = {
    1: 17,
    2: 27,
    3: 22,
    4: 23,
}
ACTIVE_LOW = True

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(message)s",
)
logger = logging.getLogger("smart_home_pro")


class RelayHardwareHAL:
    """Hardware abstraction layer for 4 independent relay channels."""

    def __init__(self, enable_gpio: bool = False) -> None:
        self._enable_gpio = enable_gpio
        self._states: Dict[int, str] = {ch: "OFF" for ch in CHANNEL_TO_BCM_PIN}
        self._gpio = None

        if self._enable_gpio:
            import RPi.GPIO as GPIO  # type: ignore

            self._gpio = GPIO
            GPIO.setmode(GPIO.BCM)
            GPIO.setwarnings(False)
            initial_level = GPIO.HIGH if ACTIVE_LOW else GPIO.LOW
            for pin in CHANNEL_TO_BCM_PIN.values():
                GPIO.setup(pin, GPIO.OUT, initial=initial_level)
            logger.info("GPIO output ENABLED (3.3V BCM mode).")
        else:
            logger.info("GPIO output DISABLED (software-only test mode).")

    def get_all_states(self) -> Dict[str, str]:
        return {str(ch): state for ch, state in self._states.items()}

    def set_channel(self, channel: int, action: str) -> str:
        if channel not in CHANNEL_TO_BCM_PIN:
            raise ValueError(f"Unsupported channel: {channel}")
        if action not in ("ON", "OFF"):
            raise ValueError(f"Unsupported action: {action}")

        if self._enable_gpio and self._gpio is not None:
            pin = CHANNEL_TO_BCM_PIN[channel]
            if ACTIVE_LOW:
                level = self._gpio.LOW if action == "ON" else self._gpio.HIGH
            else:
                level = self._gpio.HIGH if action == "ON" else self._gpio.LOW
            self._gpio.output(pin, level)

        self._states[channel] = action
        return action

    def cleanup(self) -> None:
        if self._enable_gpio and self._gpio is not None:
            self._gpio.cleanup()


class RelayWebSocketServer:
    """Unauthenticated local test WebSocket server matching the Smart Home Pro protocol."""

    def __init__(self, hal: RelayHardwareHAL) -> None:
        self._hal = hal
        self._clients: Set[WebSocketServerProtocol] = set()

    async def broadcast_state_changed(self, channel: int, state: str) -> None:
        event = json.dumps(
            {
                "type": "event",
                "event": "RELAY_STATE_CHANGED",
                "device": "relay",
                "channel": channel,
                "state": state,
                "timestamp": datetime.now(timezone.utc).isoformat(),
            }
        )
        if not self._clients:
            return
        await asyncio.gather(
            *(client.send(event) for client in list(self._clients)),
            return_exceptions=True,
        )

    async def handle_client(self, websocket: WebSocketServerProtocol, path: str = WS_PATH) -> None:
        req_path = getattr(getattr(websocket, "request", None), "path", path)
        if req_path != WS_PATH:
            await websocket.close(code=1008, reason="Invalid WebSocket path")
            return

        self._clients.add(websocket)
        logger.info("Client connected from %s (unauthenticated local test mode)", websocket.remote_address)
        try:
            async for raw_message in websocket:
                await self._handle_message(websocket, raw_message)
        except websockets.ConnectionClosed:
            pass
        finally:
            self._clients.discard(websocket)
            logger.info("Client disconnected: %s", websocket.remote_address)

    async def _handle_message(self, websocket: WebSocketServerProtocol, raw_message: str) -> None:
        try:
            data = json.loads(raw_message)
        except json.JSONDecodeError:
            await websocket.send(
                json.dumps({"type": "response", "id": "", "success": False})
            )
            return

        if not isinstance(data, dict):
            return

        msg_type = data.get("type")
        cmd_id = str(data.get("id", ""))
        device = data.get("device")
        action = str(data.get("action", "")).upper()

        if msg_type != "command" or device != "relay":
            await websocket.send(
                json.dumps({"type": "response", "id": cmd_id, "success": False})
            )
            return

        if action == "STATUS":
            await websocket.send(
                json.dumps(
                    {
                        "type": "response",
                        "id": cmd_id,
                        "success": True,
                        "device": "relay",
                        "states": self._hal.get_all_states(),
                    }
                )
            )
            return

        channel = data.get("channel")
        if not isinstance(channel, int) or channel not in CHANNEL_TO_BCM_PIN or action not in ("ON", "OFF"):
            await websocket.send(
                json.dumps(
                    {
                        "type": "response",
                        "id": cmd_id,
                        "success": False,
                        "device": "relay",
                        "channel": channel if isinstance(channel, int) else None,
                    }
                )
            )
            return

        confirmed_state = self._hal.set_channel(channel, action)
        await websocket.send(
            json.dumps(
                {
                    "type": "response",
                    "id": cmd_id,
                    "success": True,
                    "device": "relay",
                    "channel": channel,
                    "state": confirmed_state,
                }
            )
        )
        await self.broadcast_state_changed(channel, confirmed_state)


async def main() -> None:
    hal = RelayHardwareHAL(enable_gpio=ENABLE_GPIO_OUTPUT)
    server = RelayWebSocketServer(hal)
    logger.info("Starting Smart Home Pro test server on ws://%s:%d%s", HOST, PORT, WS_PATH)
    try:
        async with websockets.serve(server.handle_client, HOST, PORT):
            await asyncio.Future()
    finally:
        hal.cleanup()


if __name__ == "__main__":
    asyncio.run(main())
