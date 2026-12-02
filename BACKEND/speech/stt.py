"""
Speech-to-Text (STT) Abstraction and Providers.
"""

import logging
from abc import ABC, abstractmethod
from typing import Optional

logger = logging.getLogger("alone.speech.stt")

class SpeechToText(ABC):
    """Abstract Base Class for Speech Recognition Providers."""

    @abstractmethod
    def listen_and_transcribe(self, timeout: float = 6.0) -> Optional[str]:
        """Listen from microphone and return recognized text string."""
        pass

class LocalSTT(SpeechToText):
    """
    On-device / system-level speech recognizer.
    Uses speech_recognition package if available; falls back gracefully.
    """

    def __init__(self):
        self._recognizer = None
        self._mic = None
        try:
            # pyrefly: ignore [missing-import]
            import speech_recognition as sr
            self._recognizer = sr.Recognizer()
            self._recognizer.pause_threshold = 0.8
            self._recognizer.energy_threshold = 300
            self._mic = sr.Microphone()
            logger.info("Local STT initialized with microphone hardware.")
        except Exception as e:
            logger.warning(f"Native STT hardware/driver not available ({e}). Ready in fallback mode.")

    def listen_and_transcribe(self, timeout: float = 6.0) -> Optional[str]:
        if not self._recognizer or not self._mic:
            return None

        try:
            # pyrefly: ignore [missing-import]
            import speech_recognition as sr
            with self._mic as source:
                self._recognizer.adjust_for_ambient_noise(source, duration=0.3)
                logger.info("Listening for user command...")
                audio = self._recognizer.listen(source, timeout=timeout, phrase_time_limit=10.0)

            # Recognize using local Sphinx or Google Speech API
            text = self._recognizer.recognize_google(audio)
            logger.info(f"Recognized user speech: '{text}'")
            return text.strip()
        except Exception as e:
            logger.warning(f"STT recognition ended: {e}")
            return None

class MockSTT(SpeechToText):
    """Simulated STT for automated tests and headless terminal environments."""

    def __init__(self, predefined_text: str = "Open Chrome"):
        self.predefined_text = predefined_text

    def listen_and_transcribe(self, timeout: float = 6.0) -> Optional[str]:
        return self.predefined_text
