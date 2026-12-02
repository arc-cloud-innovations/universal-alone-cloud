"""
ALONE — Notification Manager
Dispatches real-time user alerts, macOS system notifications, and WebSocket UI broadcast events.
"""

import subprocess
from typing import Optional
from app.core.event_bus import get_event_bus, Events
from app.utils.logger import get_logger

logger = get_logger("core.notification_manager")


class NotificationManager:
    """Manages notifications across system UI overlays and native OS banners."""

    _instance: Optional["NotificationManager"] = None

    def __init__(self):
        self.bus = get_event_bus()

    @classmethod
    def get_instance(cls) -> "NotificationManager":
        if cls._instance is None:
            cls._instance = cls()
        return cls._instance

    def notify(self, title: str, message: str, level: str = "info", sound: bool = False):
        """Sends a notification via WebSocket event bus and native macOS notification center."""
        logger.info(f"Notification [{level.upper()}]: {title} - {message}")

        # Broadcast to connected UI clients
        self.bus.publish(Events.ASSISTANT_STATE_CHANGED, {
            "notification": {
                "title": title,
                "message": message,
                "level": level
            }
        })

        # Native macOS Notification Center banner
        try:
            sound_clause = 'sound name "default"' if sound else ""
            script = f'display notification "{message}" with title "{title}" {sound_clause}'
            subprocess.Popen(["osascript", "-e", script], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        except Exception as e:
            logger.debug(f"Failed to post native macOS notification: {e}")

    def notify_task_started(self, task_name: str):
        self.notify("ALONE Working", f"Started: {task_name}", level="info")

    def notify_confirmation_required(self, action_name: str, target: str):
        self.notify("Confirmation Required", f"ALONE needs your permission to {action_name} on {target}", level="warning", sound=True)

    def notify_task_completed(self, task_name: str):
        self.notify("ALONE Task Complete", f"Successfully completed: {task_name}", level="success")

    def notify_task_failed(self, task_name: str, error: str):
        self.notify("ALONE Task Failed", f"{task_name}: {error}", level="error", sound=True)

    def notify_security_warning(self, message: str):
        self.notify("Security Alert", message, level="danger", sound=True)
