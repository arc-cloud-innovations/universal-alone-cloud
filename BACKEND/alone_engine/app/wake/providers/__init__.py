from abc import ABC, abstractmethod
from typing import Optional


class BaseWakeProvider(ABC):
    """Abstract interface for pluggable wake word detector engines."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        pass

    @abstractmethod
    def detect_text(self, text: str, phrase: str) -> bool:
        """Evaluates whether text input contains the wake activation phrase."""
        pass

    @abstractmethod
    def detect_audio(self, audio_chunk: bytes, phrase: str) -> bool:
        """Evaluates whether audio chunk contains the wake phrase."""
        pass


class MockWakeProvider(BaseWakeProvider):
    """Deterministic wake provider for testing, offline simulation, and text mode."""

    @property
    def provider_name(self) -> str:
        return "mock"

    def detect_text(self, text: str, phrase: str) -> bool:
        return phrase.lower() in text.strip().lower()

    def detect_audio(self, audio_chunk: bytes, phrase: str) -> bool:
        # Fallback simulation
        return False


class PorcupineWakeProvider(BaseWakeProvider):
    """Picovoice Porcupine wake provider adapter."""

    def __init__(self, access_key: Optional[str] = None):
        self.access_key = access_key
        self.fallback = MockWakeProvider()

    @property
    def provider_name(self) -> str:
        return "porcupine"

    def detect_text(self, text: str, phrase: str) -> bool:
        return self.fallback.detect_text(text, phrase)

    def detect_audio(self, audio_chunk: bytes, phrase: str) -> bool:
        if not self.access_key:
            return False
        return False


__all__ = ["BaseWakeProvider", "MockWakeProvider", "PorcupineWakeProvider"]
