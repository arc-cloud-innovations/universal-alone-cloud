import pytest
from app.wake.detector import WakeDetector, MockWakeDetector
from app.wake.wake_state import WakeStatus
from app.wake.providers import MockWakeProvider


def test_wake_detector_text():
    detector = WakeDetector(provider=MockWakeProvider(), wake_phrase="Hey ALONE")
    assert detector.state.status == WakeStatus.IDLE

    # Should detect phrase
    assert detector.detect_in_text("Hey ALONE, what time is it?") is True
    assert detector.state.status == WakeStatus.DETECTED
    assert detector.state.detections_count == 1

    # Should not detect unrelated phrase
    detector.reset_state()
    assert detector.detect_in_text("Hello there") is False
    assert detector.state.status == WakeStatus.IDLE


def test_siri_wake_and_compound_extraction():
    detector = WakeDetector(provider=MockWakeProvider(), wake_phrase="Hey Siri")

    # 1. Hey Siri with command
    is_wake, cmd, phrase = detector.extract_wake_command("Hey Siri, open App Store")
    assert is_wake is True
    assert cmd == "open App Store"
    assert phrase.lower() == "hey siri"

    # 2. Siri with command
    is_wake, cmd, phrase = detector.extract_wake_command("Siri, what's on my screen?")
    assert is_wake is True
    assert cmd == "what's on my screen?"
    assert phrase.lower() == "siri"

    # 3. Hey ALONE with command
    is_wake, cmd, phrase = detector.extract_wake_command("Hey ALONE, create a note titled Meeting")
    assert is_wake is True
    assert cmd == "create a note titled Meeting"

    # 4. Standalone wake call
    is_wake, cmd, phrase = detector.extract_wake_command("Hey Siri")
    assert is_wake is True
    assert cmd == ""
    assert phrase.lower() == "hey siri"

    # 5. Non-wake text
    is_wake, cmd, phrase = detector.extract_wake_command("Check my memory usage")
    assert is_wake is False
    assert cmd == "Check my memory usage"
    assert phrase == ""
