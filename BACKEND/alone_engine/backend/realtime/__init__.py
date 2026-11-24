"""Backend Realtime Communication."""
from app.ipc.websocket_manager import WebSocketManager, get_ws_manager
__all__ = ["WebSocketManager", "get_ws_manager"]
