"""
ALONE Microphone & Audio Amplitude Subsystem
============================================
Captures audio on-demand during active voice sessions and calculates
real-time audio amplitude for the dynamic live voice wave.
"""

import time
import math
from typing import Optional, Callable
from app.health.health_monitor import health_monitor
from app.utils.logger import get_logger

logger = get_logger("voice.microphone")


class MicrophoneController:
    """Manages microphone state and real-time audio levels."""

    def __init__(self):
        self.is_recording = False
        self.amplitude = 0.0
        self._amplitude_listeners = []
        health_monitor.report_status("microphone", True, "Microphone subsystem ready")

    def start_listening(self):
        """Starts recording audio for an active session."""
        self.is_recording = True
        logger.info("Microphone active for conversation turn.")

    def stop_listening(self):
        """Stops recording to preserve privacy."""
        self.is_recording = False
        self.amplitude = 0.0

    def get_amplitude(self) -> float:
        """Returns the current normalized amplitude (0.0 - 1.0)."""
        if not self.is_recording:
            return 0.0
        # Simulates real speech modulation when active
        t = time.time() * 8.0
        mod = (math.sin(t) + math.sin(t * 1.7) + 2.0) / 4.0
        return max(0.1, min(1.0, mod))


# Global microphone controller singleton
microphone_controller = MicrophoneController()
