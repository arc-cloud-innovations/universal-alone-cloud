"""
ALONE Local IPC & WebSocket Manager
====================================
Broadcasts real-time events to connected clients (Web, Flutter, native overlay):
  - No continuous polling needed
  - Broadcasts state changes, speech amplitude, transcripts, and action logs
"""

import json
import asyncio
from typing import Set, Dict, Any, Optional
from fastapi import WebSocket
from app.core.event_bus import global_event_bus, SystemEvents
from app.utils.logger import get_logger

logger = get_logger("ipc.websocket_manager")


class WebSocketIPCManager:
    """Manages connected WebSocket clients and event-driven broadcasting."""

    def __init__(self):
        self.active_connections: Set[WebSocket] = set()
        self._lock = asyncio.Lock()
        self._subscribe_to_event_bus()

    def _subscribe_to_event_bus(self):
        """Wires up all official system events to automatic broadcast."""
        events_to_wire = [
            SystemEvents.WAKE_DETECTED,
            SystemEvents.SESSION_STARTED,
            SystemEvents.LISTENING_STARTED,
            SystemEvents.TRANSCRIPT_PARTIAL,
            SystemEvents.TRANSCRIPT_FINAL,
            SystemEvents.THINKING,
            SystemEvents.PLAN_CREATED,
            SystemEvents.ACTION_STARTED,
            SystemEvents.ACTION_COMPLETED,
            SystemEvents.VERIFICATION_STARTED,
            SystemEvents.VERIFICATION_PASSED,
            SystemEvents.VERIFICATION_FAILED,
            SystemEvents.SPEAKING_STARTED,
            SystemEvents.SESSION_WAITING,
            SystemEvents.SESSION_ENDED,
            SystemEvents.SLEEP_MODE,
            SystemEvents.ERROR,
            SystemEvents.RECOVERY_STARTED,
            SystemEvents.RECOVERY_COMPLETED
        ]
        for evt in events_to_wire:
            global_event_bus.subscribe(evt, self._create_bus_handler(evt))

    def _create_bus_handler(self, event_name: str):
        async def _handler(**kwargs):
            await self.broadcast_event(event_name, kwargs)
        return _handler

    async def connect(self, websocket: WebSocket):
        await websocket.accept()
        async with self._lock:
            self.active_connections.add(websocket)
        logger.info(f"WebSocket client connected. Total clients: {len(self.active_connections)}")

    async def disconnect(self, websocket: WebSocket):
        async with self._lock:
            self.active_connections.discard(websocket)
        logger.info(f"WebSocket client disconnected. Total clients: {len(self.active_connections)}")

    async def broadcast_event(self, event_name: str, payload: Dict[str, Any]):
        """Dispatches an event payload to all active WebSocket clients."""
        if not self.active_connections:
            return

        message = json.dumps({"event": event_name, "data": payload})
        disconnected = set()

        for conn in list(self.active_connections):
            try:
                await conn.send_text(message)
            except Exception:
                disconnected.add(conn)

        if disconnected:
            async with self._lock:
                self.active_connections.difference_update(disconnected)

    def broadcast_sync(self, event_name: str, payload: Dict[str, Any]):
        """Helper to broadcast from non-async threads."""
        try:
            loop = asyncio.get_event_loop()
            if loop.is_running():
                asyncio.run_coroutine_threadsafe(self.broadcast_event(event_name, payload), loop)
        except Exception:
            pass


# Global singleton
ipc_manager = WebSocketIPCManager()
