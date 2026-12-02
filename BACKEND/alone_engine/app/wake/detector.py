import os
import re
import time
import platform
import subprocess
import threading
from abc import ABC, abstractmethod
from typing import Optional, List, Tuple
from app.wake.wake_state import WakeState, WakeStatus
from app.wake.providers import BaseWakeProvider, MockWakeProvider, PorcupineWakeProvider
from app.utils.logger import get_logger

logger = get_logger("wake.detector")

DEFAULT_WAKE_PHRASES: List[str] = [
    "hey siri",
    "siri",
    "hey alone",
    "alone",
    "ok siri",
    "ok alone"
]


def play_macos_chime(sound_name: str = "Tink") -> None:
    """Plays native macOS system sound (like Siri activation) asynchronously."""
    if platform.system() == "Darwin":
        def _play():
            try:
                sound_path = f"/System/Library/Sounds/{sound_name}.aiff"
                if os.path.exists(sound_path):
                    subprocess.run(["afplay", sound_path], timeout=3, check=False)
            except Exception as e:
                logger.debug(f"macOS chime playback notice: {e}")
        threading.Thread(target=_play, daemon=True).start()


class WakeDetector:
    """High-level wake detection engine coordinating pluggable detection providers and Siri-like activations."""

    def __init__(
        self,
        provider: Optional[BaseWakeProvider] = None,
        wake_phrase: str = "Hey Siri",
        wake_phrases: Optional[List[str]] = None
    ):
        self.provider = provider or MockWakeProvider()
        self.wake_phrase = wake_phrase
        # Combine provided wake phrase with aliases (Hey Siri, Siri, Hey ALONE, ALONE, etc.)
        aliases = list(wake_phrases) if wake_phrases else list(DEFAULT_WAKE_PHRASES)
        clean_phrase = wake_phrase.strip().lower()
        if clean_phrase and clean_phrase not in [p.lower() for p in aliases]:
            aliases.insert(0, clean_phrase)
        self.wake_phrases = aliases
        self.state = WakeState(wake_phrase=wake_phrase, status=WakeStatus.IDLE)

    def detect_in_text(self, text: str) -> bool:
        """Evaluates whether text input contains any recognized wake activation phrase."""
        lower = text.strip().lower()
        # Direct check with primary provider
        if self.provider.detect_text(text, self.wake_phrase):
            self.state.status = WakeStatus.DETECTED
            self.state.detections_count += 1
            self.state.last_detected_at = time.time()
            logger.info(f"Primary wake word '{self.wake_phrase}' detected in text.")
            return True

        # Check aliases
        for phrase in self.wake_phrases:
            pattern = rf"\b{re.escape(phrase.lower())}\b"
            if re.search(pattern, lower):
                self.state.status = WakeStatus.DETECTED
                self.state.detections_count += 1
                self.state.last_detected_at = time.time()
                logger.info(f"Wake word '{phrase}' detected in text.")
                return True

        return False

    def extract_wake_command(self, text: str) -> Tuple[bool, str, str]:
        """
        Inspects text for wake phrases (e.g. 'Hey Siri', 'Siri', 'Hey ALONE').
        Returns (is_wake_detected, cleaned_command, matched_phrase).
        If only the wake phrase was spoken, cleaned_command is empty.
        If a command was appended (e.g. 'Hey Siri, search for Python tutorials'),
        the wake phrase is stripped and the clean command is returned.
        """
        stripped = text.strip()
        if not stripped:
            return False, "", ""

        # Sort aliases by length descending so longer phrases match before shorter substrings (e.g. 'hey siri' before 'siri')
        sorted_phrases = sorted(self.wake_phrases, key=len, reverse=True)

        for phrase in sorted_phrases:
            # 1. Match at the beginning of sentence: e.g. "^Hey Siri[,:\s]*"
            pattern = rf"^\s*{re.escape(phrase)}[,\s:!\?]*"
            match = re.match(pattern, stripped, flags=re.IGNORECASE)
            if match:
                cmd = stripped[match.end():].strip()
                cmd = re.sub(r"^[\s,:\-–\.]+", "", cmd).strip()
                self.state.status = WakeStatus.DETECTED
                self.state.detections_count += 1
                self.state.last_detected_at = time.time()
                logger.info(f"Wake phrase '{phrase}' matched. Extracted command: '{cmd}'")
                return True, cmd, phrase

        # 2. Match if wake phrase is standalone or surrounded by words
        for phrase in sorted_phrases:
            pattern = rf"\b{re.escape(phrase)}\b[,\s:!\?]*"
            match = re.search(pattern, stripped, flags=re.IGNORECASE)
            if match:
                # If phrase is inside sentence
                cmd = (stripped[:match.start()] + " " + stripped[match.end():]).strip()
                cmd = re.sub(r"^[\s,:\-–\.]+", "", cmd).strip()
                cmd = re.sub(r"\s+", " ", cmd)
                self.state.status = WakeStatus.DETECTED
                self.state.detections_count += 1
                self.state.last_detected_at = time.time()
                logger.info(f"Wake phrase '{phrase}' found in text. Extracted command: '{cmd}'")
                return True, cmd, phrase

        return False, stripped, ""

    def detect_in_audio(self, audio_chunk: bytes) -> bool:
        """Evaluates whether audio chunk contains the wake phrase."""
        try:
            detected = self.provider.detect_audio(audio_chunk, self.wake_phrase)
            if detected:
                self.state.status = WakeStatus.DETECTED
                self.state.detections_count += 1
                self.state.last_detected_at = time.time()
                logger.info(f"Wake word '{self.wake_phrase}' detected in audio stream.")
            return detected
        except Exception as e:
            self.state.status = WakeStatus.ERROR
            self.state.error_message = str(e)
            logger.error(f"Wake detection error: {e}")
            return False

    def reset_state(self) -> None:
        self.state.status = WakeStatus.IDLE


class MockWakeDetector(WakeDetector):
    """Backwards-compatible mock detector."""
    def __init__(self, wake_phrase: str = "Hey Siri"):
        super().__init__(provider=MockWakeProvider(), wake_phrase=wake_phrase)


class PorcupineWakeDetector(WakeDetector):
    """Backwards-compatible porcupine detector."""
    def __init__(self, access_key: Optional[str] = None, wake_phrase: str = "Hey Siri"):
        super().__init__(provider=PorcupineWakeProvider(access_key=access_key), wake_phrase=wake_phrase)


def get_wake_detector(provider: str = "mock", access_key: Optional[str] = None, wake_phrase: str = "Hey Siri") -> WakeDetector:
    if provider.lower() == "porcupine":
        p = PorcupineWakeProvider(access_key=access_key)
    else:
        p = MockWakeProvider()
    return WakeDetector(provider=p, wake_phrase=wake_phrase)
