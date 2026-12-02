"""
ALONE Health Monitor & Recovery Engine
======================================
Monitors the 13 required core subsystems:
  1. Wake Engine
  2. Microphone
  3. STT (Speech to Text)
  4. TTS (Text to Speech)
  5. AI Core (Brain)
  6. Command Router
  7. Memory
  8. Tools Registry
  9. Universal UI Agent
  10. Device Agent
  11. Floating UI (HUD)
  12. IPC / WebSocket
  13. Session Manager

Implements self-healing restart routines so one subsystem failure never crashes ALONE.
"""

import time
import threading
from typing import Dict, Any, Callable, Optional
from app.core.event_bus import global_event_bus, SystemEvents
from app.utils.logger import get_logger

logger = get_logger("health.monitor")


class SubsystemStatus:
    HEALTHY = "HEALTHY"
    DEGRADED = "DEGRADED"
    RECOVERING = "RECOVERING"
    UNHEALTHY = "UNHEALTHY"


class HealthMonitor:
    """Supervises subsystem operational states and executes non-fatal auto-recovery."""

    def __init__(self):
        self._subsystems: Dict[str, Dict[str, Any]] = {
            "wake_engine": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "microphone": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "stt": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "tts": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "ai_core": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "command_router": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "memory": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "tools": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "universal_ui_agent": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "device_agent": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "floating_ui": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "ipc_websocket": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0},
            "session_manager": {"status": SubsystemStatus.HEALTHY, "recoverable": True, "last_check": time.time(), "restarts": 0}
        }
        self._recovery_handlers: Dict[str, Callable[[], bool]] = {}
        self._lock = threading.Lock()

    def register_recovery_handler(self, subsystem_name: str, handler: Callable[[], bool]):
        """Registers a custom recovery routine (e.g. restart wake detector or re-init HUD)."""
        self._recovery_handlers[subsystem_name] = handler

    def report_status(self, subsystem_name: str, is_healthy: bool, detail: Optional[str] = None):
        """Updates health telemetry for a specific subsystem."""
        with self._lock:
            if subsystem_name in self._subsystems:
                new_status = SubsystemStatus.HEALTHY if is_healthy else SubsystemStatus.UNHEALTHY
                self._subsystems[subsystem_name]["status"] = new_status
                self._subsystems[subsystem_name]["last_check"] = time.time()
                if detail:
                    self._subsystems[subsystem_name]["detail"] = detail

                if not is_healthy and self._subsystems[subsystem_name]["recoverable"]:
                    self.trigger_recovery(subsystem_name)

    def trigger_recovery(self, subsystem_name: str) -> bool:
        """Attempts self-healing restart for a degraded subsystem."""
        logger.warning(f"[HEALTH_MONITOR] Triggering recovery for subsystem '{subsystem_name}'")
        global_event_bus.emit_sync(SystemEvents.RECOVERY_STARTED, subsystem=subsystem_name)

        with self._lock:
            self._subsystems[subsystem_name]["status"] = SubsystemStatus.RECOVERING
            self._subsystems[subsystem_name]["restarts"] += 1

        handler = self._recovery_handlers.get(subsystem_name)
        recovered = False
        if handler:
            try:
                recovered = handler()
            except Exception as e:
                logger.error(f"[HEALTH_MONITOR] Recovery handler for '{subsystem_name}' failed: {e}")

        with self._lock:
            if recovered:
                self._subsystems[subsystem_name]["status"] = SubsystemStatus.HEALTHY
                logger.info(f"[HEALTH_MONITOR] Subsystem '{subsystem_name}' successfully recovered.")
                global_event_bus.emit_sync(SystemEvents.RECOVERY_COMPLETED, subsystem=subsystem_name, success=True)
            else:
                self._subsystems[subsystem_name]["status"] = SubsystemStatus.DEGRADED
                logger.warning(f"[HEALTH_MONITOR] Subsystem '{subsystem_name}' degraded; assistant remains operational.")
                global_event_bus.emit_sync(SystemEvents.RECOVERY_COMPLETED, subsystem=subsystem_name, success=False)

        return recovered

    def get_full_health_report(self) -> Dict[str, Any]:
        """Returns consolidated health report across all 13 subsystems."""
        with self._lock:
            all_healthy = all(s["status"] == SubsystemStatus.HEALTHY for s in self._subsystems.values())
            return {
                "overall_status": "HEALTHY" if all_healthy else "DEGRADED",
                "subsystems": dict(self._subsystems),
                "timestamp": time.time()
            }


# Global health monitor singleton
health_monitor = HealthMonitor()
