import pytest
from app.core.assistant import Assistant
from app.voice.voice_session import VoiceSession
from app.voice.providers.stt_provider import MockSTTProvider
from app.voice.providers.tts_provider import MockTTSProvider
from app.database.database import Database


def test_voice_pipeline_flow(tmp_path):
    db_file = str(tmp_path / "voice_pipeline.db")
    db = Database(db_path=db_file)

    stt = MockSTTProvider(predefined_text="Check my RAM")
    tts = MockTTSProvider()

    assistant = Assistant(stt=stt, tts=tts, database=db)
    voice_session = VoiceSession(stt=stt, tts=tts)

    # Process a simulated voice turn
    response = voice_session.process_voice_turn(
        audio_data=b"\x00" * 1024,
        on_text_recognized=lambda text: assistant.handle_user_input(text)
    )

    assert "ram" in response.lower() or "%" in response
    assert tts.last_spoken == response
