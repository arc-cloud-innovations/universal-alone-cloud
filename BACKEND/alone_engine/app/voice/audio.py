import sys
import subprocess
from typing import Optional
from app.utils.logger import get_logger

logger = get_logger("voice.audio")


class AudioPlayer:
    """Manages audio feedback and speech playback."""

    @staticmethod
    def play_sound(sound_name: str) -> None:
        """Plays system feedback chimes on macOS if available."""
        if sys.platform == "darwin":
            sound_path = f"/System/Library/Sounds/{sound_name}.aiff"
            try:
                subprocess.Popen(["afplay", sound_path], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            except Exception:
                pass
