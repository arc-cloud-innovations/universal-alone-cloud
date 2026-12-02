"""ALONE Live Voice Wave & Floating Interface Package."""

from ui.floating_orb.wave_state import WaveState
from ui.floating_orb.wave_animation import WaveAnimationEngine
from ui.floating_orb.wave_renderer import WaveRenderer
from ui.floating_orb.floating_window import FloatingWaveWindow
from ui.floating_orb.alone_wave import AloneLiveVoiceWave

FloatingOrb = AloneLiveVoiceWave

__all__ = [
    "WaveState",
    "WaveAnimationEngine",
    "WaveRenderer",
    "FloatingWaveWindow",
    "AloneLiveVoiceWave",
    "FloatingOrb",
]
