"""
ALONE Local IPC Subsystem
=========================
Event-driven WebSocket and message broker connecting backend engine to UI clients.
"""

from app.ipc.websocket_manager import ipc_manager

__all__ = ["ipc_manager"]
