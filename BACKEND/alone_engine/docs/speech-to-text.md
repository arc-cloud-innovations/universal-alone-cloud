# Speech-to-Text Subsystem

ALONE defines the `SpeechToTextProvider` interface in `app/voice/providers/stt_provider.py`.

## Responsibilities
- Audio data capture & buffering.
- Voice activity detection (VAD) to trim silence.
- Conversion of audio samples into text.
- Timeout and error handling without dropping the main application runtime.

## Supported Providers
- **`MockSTTProvider`**: Fast deterministic mock transcription for testing.
- **`WhisperSTTProvider`**: Cloud or local Whisper speech recognition.
