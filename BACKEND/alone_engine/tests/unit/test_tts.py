import pytest
from app.voice.text_to_speech import get_tts_provider, MockTTSProvider


def test_tts_provider():
    provider = get_tts_provider("mock")
    assert isinstance(provider, MockTTSProvider)
    assert provider.is_available() is True

    provider.speak("Hello ALONE")
    assert provider.last_spoken == "Hello ALONE"
