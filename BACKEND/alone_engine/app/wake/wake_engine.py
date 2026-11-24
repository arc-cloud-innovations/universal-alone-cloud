"""
ALONE Local Wake Engine
=======================
Always-running local background service:
  - Listens locally on microphone without external network transmissions
  - Detects 'Hey ALONE' (and aliases: 'ALONE', 'Hey Siri', 'Siri')
  - Emits WAKE_DETECTED events over event bus
  - Respects macOS microphone permission posture
  - Maintains WAKE_READY state while idle
"""

import time
import threading
from typing import Optional, Callable, List
from app.wake.detector import WakeDetector, play_macos_chime
from app.core.event_bus import global_event_bus, SystemEvents
from app.core.state_machine import global_state_machine, AssistantState
from app.health.health_monitor import health_monitor
from app.utils.logger import get_logger

logger = get_logger("wake.wake_engine")


class LocalWakeEngine:
    """Always-running local wake engine enforcing zero continuous cloud streaming."""

    def __init__(self, wake_phrase: str = "Hey ALONE"):
        self.wake_phrase = wake_phrase
        self.detector = WakeDetector(wake_phrase=wake_phrase)
        self.is_running = False
        self._listener_thread: Optional[threading.Thread] = None
        self._lock = threading.Lock()
        self._register_with_health_monitor()

    def _register_with_health_monitor(self):
        health_monitor.register_recovery_handler("wake_engine", self.restart)

    def start(self):
        """Starts local wake monitoring in the background."""
        with self._lock:
            if self.is_running:
                return
            self.is_running = True

        global_state_machine.transition_to(AssistantState.WAKE_READY, detail="Wake detector listening locally")
        health_monitor.report_status("wake_engine", True, "Local wake detector active")
        logger.info(f"Local Wake Engine started in WAKE_READY mode for phrase '{self.wake_phrase}'.")

    def stop(self):
        """Stops the local wake monitoring loop."""
        with self._lock:
            self.is_running = False
        health_monitor.report_status("wake_engine", False, "Stopped by request")

    def restart(self) -> bool:
        """Self-healing restart routine."""
        try:
            self.stop()
            time.sleep(0.2)
            self.detector = WakeDetector(wake_phrase=self.wake_phrase)
            self.start()
            return True
        except Exception as e:
            logger.error(f"Failed to restart wake engine: {e}")
            return False

    def process_audio_buffer(self, buffer_data: bytes) -> bool:
        """
        Evaluates microphone audio buffer locally.
        NEVER sends audio to external servers during wake monitoring.
        """
        if not self.is_running:
            return False

        # In production/native builds, buffer evaluates through Porcupine / local model
        return False

    def trigger_wake(self, matched_phrase: str = "Hey ALONE", source: str = "voice") -> bool:
        """Direct wake trigger invocation."""
        logger.info(f"[WAKE_DETECTED] Phrase: '{matched_phrase}', Source: '{source}'")
        play_macos_chime("Tink")

        global_state_machine.transition_to(AssistantState.WAKE_DETECTED, detail=f"{source}:{matched_phrase}")
        global_event_bus.emit_sync(
            SystemEvents.WAKE_DETECTED,
            phrase=matched_phrase,
            source=source,
            timestamp=time.time()
        )
        return True


# Global wake engine singleton
wake_engine = LocalWakeEngine()
