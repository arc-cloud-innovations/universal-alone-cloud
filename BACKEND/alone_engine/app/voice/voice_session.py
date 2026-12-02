from typing import Callable, Optional
from app.voice.speech_to_text import SpeechToText
from app.voice.text_to_speech import TextToSpeech
from app.utils.logger import get_logger

logger = get_logger("voice.voice_session")


class VoiceSession:
    """Coordinates voice interaction flow between audio hardware, STT, Core, and TTS."""

    def __init__(self, stt: SpeechToText, tts: TextToSpeech):
        self.stt = stt
        self.tts = tts

    def speak_response(self, text: str) -> None:
        logger.info(f"Speaking response: '{text}'")
        self.tts.speak(text)

    def process_voice_turn(self, audio_data: bytes, on_text_recognized: Callable[[str], str]) -> str:
        """Transcribes input audio, passes to command runner, and speaks the response."""
        transcript = self.stt.transcribe(audio_data)
        logger.info(f"Transcribed voice utterance: '{transcript}'")
        response_text = on_text_recognized(transcript)
        self.speak_response(response_text)
        return response_text
