from typing import Optional
from app.voice.providers.tts_provider import (
    TextToSpeechProvider, MacOSSayTTSProvider, MockTTSProvider, CloudTTSProvider
)
from app.utils.logger import get_logger

logger = get_logger("voice.tts")

# Aliases for backwards compatibility
TextToSpeech = TextToSpeechProvider
MacOSSayTTS = MacOSSayTTSProvider
MockTTS = MockTTSProvider
ElevenLabsTTS = CloudTTSProvider


def get_tts_provider(provider_type: str = "macos_say", api_key: Optional[str] = None) -> TextToSpeechProvider:
    p = provider_type.lower()
    if p in ("elevenlabs", "cloud"):
        return CloudTTSProvider(api_key=api_key)
    elif p == "mock":
        return MockTTSProvider()
    return MacOSSayTTSProvider()
