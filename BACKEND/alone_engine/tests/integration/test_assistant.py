import pytest
from app.core.assistant import Assistant
from app.core.state import AssistantState
from app.voice.text_to_speech import MockTTS
from app.voice.speech_to_text import MockSTT
from app.wake.detector import MockWakeDetector
from app.database.database import Database


def test_assistant_full_lifecycle(tmp_path):
    db_file = str(tmp_path / "test_alone.db")
    db = Database(db_path=db_file)

    assistant = Assistant(
        tts=MockTTS(),
        stt=MockSTT(),
        wake_detector=MockWakeDetector("Hey ALONE"),
        database=db
    )

    # 1. Activation with wake phrase
    wake_resp = assistant.handle_user_input("Hey ALONE")
    assert "here" in wake_resp.lower()
    assert assistant.session_manager.is_session_active() is True

    # 2. Continuous commands without repeating wake word
    ram_resp = assistant.handle_user_input("Check my RAM")
    assert "ram" in ram_resp.lower() or "%" in ram_resp

    # 3. System diagnostics command
    sys_resp = assistant.handle_user_input("Check my system")
    assert "cpu" in sys_resp.lower() or "ram" in sys_resp.lower() or "macos" in sys_resp.lower()

    # 4. Running applications
    apps_resp = assistant.handle_user_input("Show running applications")
    assert "applications" in apps_resp.lower()

    # 5. Sleep command
    sleep_resp = assistant.handle_user_input("ALONE, go to sleep")
    assert "sleep" in sleep_resp.lower()
    assert assistant.session_manager.is_session_active() is False
    assert assistant.state_machine.current_state == AssistantState.IDLE


def test_assistant_siri_compound_command(tmp_path):
    db_file = str(tmp_path / "test_siri.db")
    db = Database(db_path=db_file)

    assistant = Assistant(
        tts=MockTTS(),
        stt=MockSTT(),
        wake_detector=MockWakeDetector("Hey Siri"),
        database=db
    )

    # Initial state should be idle
    assert assistant.session_manager.is_session_active() is False

    # One-shot Siri activation with immediate command
    resp = assistant.handle_user_input("Hey Siri, Check my RAM")
    assert assistant.session_manager.is_session_active() is True
    assert "ram" in resp.lower() or "%" in resp
