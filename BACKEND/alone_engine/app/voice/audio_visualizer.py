"""Audio Level Analyzer and Visualizer Telemetry Engine for ALONE.

Analyzes real-time microphone amplitude levels and synthetic TTS speech envelopes,
dispatching normalized volume events (0.0 to 1.0) to UI wave renderers.
"""

import math
import time
from typing import Callable, List, Optional
from app.utils.logger import get_logger

logger = get_logger("voice.audio_visualizer")


class AudioVisualizer:
    """Computes and broadcasts normalized audio levels for live waveform rendering."""

    def __init__(self):
        self._listeners: List[Callable[[float], None]] = []
        self._current_level: float = 0.0
        self._is_active: bool = False
        self._simulated_phase: float = 0.0

    def add_listener(self, callback: Callable[[float], None]) -> None:
        """Subscribes a listener to audio amplitude updates."""
        if callback not in self._listeners:
            self._listeners.append(callback)

    def remove_listener(self, callback: Callable[[float], None]) -> None:
        """Unsubscribes a listener."""
        if callback in self._listeners:
            self._listeners.remove(callback)

    def emit_level(self, level: float) -> None:
        """Broadcasts a normalized volume level (0.0 to 1.0) to all listeners."""
        clamped = max(0.0, min(1.0, float(level)))
        self._current_level = clamped
        for listener in self._listeners:
            try:
                listener(clamped)
            except Exception as e:
                logger.debug(f"Audio level listener notice: {e}")

    def simulate_speech_burst(self, duration: float = 2.0, intensity: float = 0.8) -> None:
        """Generates dynamic synthetic voice envelope modulation during TTS/mock speaking."""
        steps = int(duration * 20)
        dt = duration / max(1, steps)
        for i in range(steps):
            self._simulated_phase += 0.3
            # Multitone voice harmonic envelope
            val = intensity * (
                0.4 +
                0.3 * math.sin(self._simulated_phase * 2.1) +
                0.2 * math.cos(self._simulated_phase * 4.7) +
                0.1 * math.sin(self._simulated_phase * 8.3)
            )
            self.emit_level(max(0.05, min(1.0, val)))
            time.sleep(dt)
        self.emit_level(0.0)

    @property
    def current_level(self) -> float:
        return self._current_level


# Global singleton instance
_audio_visualizer_instance: Optional[AudioVisualizer] = None


def get_audio_visualizer() -> AudioVisualizer:
    global _audio_visualizer_instance
    if _audio_visualizer_instance is None:
        _audio_visualizer_instance = AudioVisualizer()
    return _audio_visualizer_instance
