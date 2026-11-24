"""Parametric Wave Animation Engine for ALONE Live Voice Wave.

Calculates multi-harmonic mathematical curve coordinate sets encircling
an open central core, driven by real-time audio amplitude and state dynamics.
"""

import math
from typing import List, Tuple, Dict, Any
from ui.floating_orb.wave_state import WaveState


class WaveAnimationEngine:
    """Computes fluid, multi-layered flowing harmonic wave line coordinates."""

    def __init__(self, sample_points: int = 64):
        self.sample_points = sample_points
        self.tick: float = 0.0
        self.current_audio_level: float = 0.0
        self.target_audio_level: float = 0.0

    def set_audio_level(self, level: float) -> None:
        """Sets target audio amplitude level (0.0 to 1.0)."""
        self.target_audio_level = max(0.0, min(1.0, float(level)))

    def update(self, dt: float = 0.05) -> None:
        """Advances physics clock and smoothly interpolates audio amplitude."""
        self.tick += dt
        # Smooth exponential damping
        alpha = 0.25
        self.current_audio_level += (self.target_audio_level - self.current_audio_level) * alpha

    def compute_wave_layers(
        self,
        center_x: float,
        center_y: float,
        base_radius: float,
        state: WaveState
    ) -> Dict[str, List[Tuple[float, float]]]:
        """Generates 4 layered closed parametric curve point sets encircling the center."""
        
        # State-dependent physics modifiers
        if state == WaveState.IDLE:
            speed = 0.8
            base_amp = 8.0
            audio_factor = 10.0
            harmonics = 3
        elif state == WaveState.LISTENING:
            speed = 1.8
            base_amp = 14.0
            audio_factor = 42.0  # highly sensitive to microphone voice
            harmonics = 4
        elif state == WaveState.THINKING:
            speed = 0.6
            base_amp = 18.0
            audio_factor = 5.0
            harmonics = 5
        elif state == WaveState.WORKING:
            speed = 2.4
            base_amp = 20.0
            audio_factor = 15.0
            harmonics = 6
        elif state == WaveState.SPEAKING:
            speed = 2.0
            base_amp = 16.0
            audio_factor = 38.0  # highly reactive to TTS speech
            harmonics = 4
        elif state == WaveState.SLEEPING:
            speed = 0.3
            base_amp = 3.0
            audio_factor = 2.0
            harmonics = 2
        elif state == WaveState.ERROR:
            speed = 3.0
            base_amp = 12.0
            audio_factor = 8.0
            harmonics = 7
        else:
            speed = 1.0
            base_amp = 10.0
            audio_factor = 15.0
            harmonics = 3

        effective_amp = base_amp + (self.current_audio_level * audio_factor)
        t = self.tick * speed

        layers = {
            "purple": [],
            "pink": [],
            "orange": [],
            "white": []
        }

        # Compute closed loop curves around the central circle
        for i in range(self.sample_points + 1):
            theta = (2.0 * math.pi * i) / self.sample_points
            cos_t = math.cos(theta)
            sin_t = math.sin(theta)

            # Layer 1: Deep undulating purple wave (primary harmonic)
            r_purple = base_radius + effective_amp * 0.9 * math.sin(harmonics * theta + t) + \
                       (effective_amp * 0.4 * math.cos(2 * theta - t * 0.8))
            layers["purple"].append((
                center_x + r_purple * cos_t,
                center_y + r_purple * sin_t
            ))

            # Layer 2: Radiant pink/magenta wave (frequency overtone)
            r_pink = base_radius + effective_amp * 1.1 * math.sin((harmonics + 1) * theta - t * 1.2 + 0.8) + \
                     (effective_amp * 0.3 * math.sin(3 * theta + t))
            layers["pink"].append((
                center_x + r_pink * cos_t,
                center_y + r_pink * sin_t
            ))

            # Layer 3: Sunset orange wave (high frequency detail)
            r_orange = base_radius + effective_amp * 0.7 * math.cos((harmonics + 2) * theta + t * 1.5 + 1.6) + \
                       (effective_amp * 0.5 * math.sin(theta - t * 0.5))
            layers["orange"].append((
                center_x + r_orange * cos_t,
                center_y + r_orange * sin_t
            ))

            # Layer 4: Luminescent white/cyan energy core
            r_white = base_radius + effective_amp * 0.5 * math.sin((harmonics - 1) * theta + t * 1.1) + \
                      (effective_amp * 0.2 * math.cos(4 * theta + t * 2.0))
            layers["white"].append((
                center_x + r_white * cos_t,
                center_y + r_white * sin_t
            ))

        return layers
