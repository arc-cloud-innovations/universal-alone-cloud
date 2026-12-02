import pytest
from app.voice.speech_to_text import get_stt_provider, MockSTTProvider


def test_stt_provider():
    provider = get_stt_provider("mock")
    assert isinstance(provider, MockSTTProvider)
    assert provider.is_available() is True

    # Test transcription
    result = provider.transcribe(b"fake_audio_bytes")
    assert isinstance(result, str)
    assert len(result) > 0
