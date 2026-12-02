"""
ALONE Speech-to-Text (STT) Subsystem
====================================
Transcribes voice commands into text on-demand after wake activation.
"""

from typing import Optional
from app.voice.speech_to_text import get_stt_provider, SpeechToTextProvider
from app.core.event_bus import global_event_bus, SystemEvents
from app.health.health_monitor import health_monitor
from app.utils.logger import get_logger

logger = get_logger("voice.stt")


class STTService:
    def __init__(self, provider_type: str = "mock"):
        self.provider = get_stt_provider(provider_type)
        health_monitor.report_status("stt", True, f"STT Provider: {provider_type}")

    def transcribe(self, audio_data: bytes) -> str:
        global_event_bus.emit_sync(SystemEvents.LISTENING_STARTED)
        text = self.provider.transcribe(audio_data)
        global_event_bus.emit_sync(SystemEvents.TRANSCRIPT_FINAL, text=text)
        return text


stt_service = STTService()
