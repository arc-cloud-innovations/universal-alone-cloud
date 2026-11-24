from typing import Optional
from app.voice.providers.stt_provider import SpeechToTextProvider, MockSTTProvider, WhisperSTTProvider
from app.utils.logger import get_logger

logger = get_logger("voice.stt")

# Aliases for backwards compatibility
SpeechToText = SpeechToTextProvider
MockSTT = MockSTTProvider
WhisperSTT = WhisperSTTProvider


def get_stt_provider(provider_type: str = "mock", api_key: Optional[str] = None) -> SpeechToTextProvider:
    p = provider_type.lower()
    if p == "whisper":
        return WhisperSTTProvider(api_key=api_key)
    return MockSTTProvider()
