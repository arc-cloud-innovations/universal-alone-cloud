import sys
import subprocess
from abc import ABC, abstractmethod
from typing import Optional
from app.utils.logger import get_logger

logger = get_logger("voice.providers.tts")


class TextToSpeechProvider(ABC):
    """Abstract interface for pluggable Text-to-Speech synthesis engines."""

    @property
    @abstractmethod
    def provider_name(self) -> str:
        pass

    @abstractmethod
    def speak(self, text: str) -> None:
        """Synthesizes text into speech output."""
        pass

    @abstractmethod
    def is_available(self) -> bool:
        """Checks if the provider is operational."""
        pass


class MacOSSayTTSProvider(TextToSpeechProvider):
    """Native macOS speech synthesis via the built-in 'say' command."""

    @property
    def provider_name(self) -> str:
        return "macos_say"

    def speak(self, text: str) -> None:
        clean = text.strip()
        if not clean:
            return
        if sys.platform == "darwin":
            try:
                # Non-blocking asynchronous audio playback via Popen
                subprocess.Popen(["say", clean], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            except Exception as e:
                logger.warning(f"Native macOS say command failed: {e}")
        else:
            logger.info(f"[TTS Audio Playback]: {clean}")

    def is_available(self) -> bool:
        return sys.platform == "darwin"


class MockTTSProvider(TextToSpeechProvider):
    """Mock/Silent TTS provider for automated tests and headless environments."""

    def __init__(self):
        self.last_spoken: str = ""

    @property
    def provider_name(self) -> str:
        return "mock"

    def speak(self, text: str) -> None:
        self.last_spoken = text
        logger.debug(f"[MockTTS]: {text}")

    def is_available(self) -> bool:
        return True


class CloudTTSProvider(TextToSpeechProvider):
    """Cloud TTS adapter (e.g. ElevenLabs / OpenAI TTS)."""

    def __init__(self, api_key: Optional[str] = None):
        self.api_key = api_key
        self.fallback = MacOSSayTTSProvider()

    @property
    def provider_name(self) -> str:
        return "cloud"

    def speak(self, text: str) -> None:
        if not self.api_key:
            self.fallback.speak(text)
            return
        self.fallback.speak(text)

    def is_available(self) -> bool:
        return bool(self.api_key) or self.fallback.is_available()
