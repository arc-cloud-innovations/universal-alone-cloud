"""
ALONE Text-to-Speech (TTS) Subsystem
====================================
Speaks assistant responses using native macOS speech synthesizers or neural voices.
"""

import subprocess
import threading
from typing import Optional
from app.core.event_bus import global_event_bus, SystemEvents
from app.health.health_monitor import health_monitor
from app.utils.logger import get_logger

logger = get_logger("voice.tts")


class TTSService:
    def __init__(self, voice_name: str = "Samantha"):
        self.voice_name = voice_name
        health_monitor.report_status("tts", True, f"TTS Voice: {voice_name}")

    def speak(self, text: str, blocking: bool = False):
        """Speaks response text asynchronously."""
        if not text:
            return

        def _do_speak():
            global_event_bus.emit_sync(SystemEvents.SPEAKING_STARTED, text=text)
            try:
                subprocess.run(["say", "-v", self.voice_name, text], check=False)
            except Exception as e:
                logger.error(f"TTS execution error: {e}")

        if blocking:
            _do_speak()
        else:
            threading.Thread(target=_do_speak, daemon=True).start()


tts_service = TTSService()
