"""
Speech & Voice Pipeline for ALONE.
Separates lightweight on-device wake-word detection from heavy reasoning models,
and integrates STT and TTS.
"""

import logging
from typing import Optional

logger = logging.getLogger("alone.speech")


class LightweightWakeDetector:
    """Lightweight wake-word detector.
    Never streams continuous microphone audio to cloud or reasoning LLMs.
    Only triggers subsequent pipeline stages upon activation.
    """

    WAKE_PHRASES = ["hey alone", "alone", "hey siri"]

    def detect_phrase(self, text_or_audio_snippet: str) -> Optional[str]:
        lower = text_or_audio_snippet.strip().lower()
        for phrase in self.WAKE_PHRASES:
            if phrase in lower:
                return phrase
        return None


class SpeechToTextService:
    """Speech to Text provider interface with graceful fallback."""

    def __init__(self):
        self._stt = None
        try:
            from speech.stt import LocalSTT
            self._stt = LocalSTT()
        except Exception:
            self._stt = None

    def transcribe(self, audio_data: Optional[bytes] = None, text_fallback: str = "") -> str:
        if self._stt is not None:
            res = self._stt.listen_and_transcribe()
            if res:
                return res
        return text_fallback


class TextToSpeechService:
    """TTS voice feedback service."""

    def speak(self, text: str) -> None:
        logger.info(f"[ALONE TTS]: {text[:80]}...")
