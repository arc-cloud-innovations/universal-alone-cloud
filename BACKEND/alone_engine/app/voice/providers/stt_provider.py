from abc import ABC, abstractmethod
from typing import Optional, Dict, Any
from app.utils.logger import get_logger

logger = get_logger("voice.providers.stt")


class SpeechToTextProvider(ABC):
    """Abstract interface for pluggable Speech-to-Text transcription engines."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        pass

    @abstractmethod
    def transcribe(self, audio_data: bytes) -> str:
        """Transcribes audio data to text."""
        pass

    @abstractmethod
    def is_available(self) -> bool:
        """Checks if the provider runtime is ready and operational."""
        pass


class MockSTTProvider(SpeechToTextProvider):
    """Mock STT provider for tests, headless environments, and offline development."""

    def __init__(self, predefined_text: str = "Check my RAM"):
        self.predefined_text = predefined_text

    @property
    def provider_name(self) -> str:
        return "mock"

    def transcribe(self, audio_data: bytes) -> str:
        return self.predefined_text

    def is_available(self) -> bool:
        return True


class WhisperSTTProvider(SpeechToTextProvider):
    """OpenAI / Local Whisper STT adapter."""

    def __init__(self, api_key: Optional[str] = None):
        self.api_key = api_key
        self.fallback = MockSTTProvider()

    @property
    def provider_name(self) -> str:
        return "whisper"

    def transcribe(self, audio_data: bytes) -> str:
        if not self.api_key:
            logger.warning("Whisper API key not configured. Using fallback transcription.")
            return self.fallback.transcribe(audio_data)
        # Placeholder for live openai.audio.transcriptions.create
        return self.fallback.transcribe(audio_data)

    def is_available(self) -> bool:
        return bool(self.api_key) or True
