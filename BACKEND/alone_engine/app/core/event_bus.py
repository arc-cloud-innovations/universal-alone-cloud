"""
ALONE Event Bus & System Events
===============================
Decoupled asynchronous event broker for ALONE system modules.
Exports official system-wide event types and pub/sub broker.
"""

import asyncio
from typing import Callable, Dict, List, Any
from app.utils.logger import get_logger

logger = get_logger("event_bus")


# -----------------------------------------------------------------------------
# Official ALONE System Event Constants
# -----------------------------------------------------------------------------
class SystemEvents:
    DEVICE_CONNECTED = "DEVICE_CONNECTED"
    DEVICE_DISCONNECTED = "DEVICE_DISCONNECTED"
    DEVICE_STATUS = "DEVICE_STATUS"
    HEARTBEAT = "HEARTBEAT"

    WAKE_DETECTED = "WAKE_DETECTED"
    SESSION_STARTED = "SESSION_STARTED"
    LISTENING_STARTED = "LISTENING_STARTED"
    TRANSCRIPT_PARTIAL = "TRANSCRIPT_PARTIAL"
    TRANSCRIPT_FINAL = "TRANSCRIPT_FINAL"
    THINKING = "THINKING"
    
    USER_COMMAND = "USER_COMMAND"
    TASK_CREATED = "TASK_CREATED"
    TASK_PROGRESS = "TASK_PROGRESS"
    PLAN_CREATED = "PLAN_CREATED"
    
    ACTION_REQUEST = "ACTION_REQUEST"
    ACTION_STARTED = "ACTION_STARTED"
    ACTION_COMPLETED = "ACTION_COMPLETED"
    ACTION_RESULT = "ACTION_RESULT"
    
    SCREEN_CONTEXT = "SCREEN_CONTEXT"
    VERIFICATION_STARTED = "VERIFICATION_STARTED"
    VERIFICATION_PASSED = "VERIFICATION_PASSED"
    VERIFICATION_FAILED = "VERIFICATION_FAILED"
    VERIFICATION_RESULT = "VERIFICATION_RESULT"
    
    CONFIRMATION_REQUIRED = "CONFIRMATION_REQUIRED"
    TASK_COMPLETED = "TASK_COMPLETED"
    TASK_FAILED = "TASK_FAILED"
    
    SPEAKING_STARTED = "SPEAKING_STARTED"
    SESSION_WAITING = "SESSION_WAITING"
    SESSION_ENDED = "SESSION_ENDED"
    SLEEP_MODE = "SLEEP_MODE"
    ASSISTANT_STATE_CHANGED = "ASSISTANT_STATE_CHANGED"
    ERROR = "ERROR"
    RECOVERY_STARTED = "RECOVERY_STARTED"
    RECOVERY_COMPLETED = "RECOVERY_COMPLETED"


class EventBus:
    """Decoupled asynchronous event broker for ALONE system modules."""

    def __init__(self):
        self._listeners: Dict[str, List[Callable[..., Any]]] = {}

    def subscribe(self, event_name: str, callback: Callable[..., Any]) -> None:
        if event_name not in self._listeners:
            self._listeners[event_name] = []
        if callback not in self._listeners[event_name]:
            self._listeners[event_name].append(callback)

    def unsubscribe(self, event_name: str, callback: Callable[..., Any]) -> None:
        if event_name in self._listeners and callback in self._listeners[event_name]:
            self._listeners[event_name].remove(callback)

    async def emit(self, event_name: str, **kwargs: Any) -> None:
        """Dispatches event asynchronously to all registered listeners."""
        listeners = list(self._listeners.get(event_name, []))
        for callback in listeners:
            try:
                if asyncio.iscoroutinefunction(callback):
                    await callback(**kwargs)
                else:
                    callback(**kwargs)
            except Exception as e:
                logger.error(f"Error executing async listener for '{event_name}': {e}", exc_info=True)

    def emit_sync(self, event_name: str, **kwargs: Any) -> None:
        """Dispatches event synchronously to all registered listeners."""
        listeners = list(self._listeners.get(event_name, []))
        for callback in listeners:
            try:
                if not asyncio.iscoroutinefunction(callback):
                    callback(**kwargs)
            except Exception as e:
                logger.error(f"Error executing sync listener for '{event_name}': {e}", exc_info=True)

    def publish(self, event_name: str, payload: Any = None) -> None:
        """Publishes an event synchronously with payload dict."""
        data = payload if isinstance(payload, dict) else {"data": payload}
        self.emit_sync(event_name, **data)


# Global event bus singleton
global_event_bus = EventBus()
Events = SystemEvents


def get_event_bus() -> EventBus:
    return global_event_bus
