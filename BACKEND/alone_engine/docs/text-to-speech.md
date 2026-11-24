# Text-to-Speech Subsystem

The `TextToSpeechProvider` interface in `app/voice/providers/tts_provider.py` synthesizes text responses into audible speech.

## Providers
- **`MacOSSayTTSProvider`**: Native macOS speech engine using the Darwin `say` utility. Zero cloud latency and zero external dependency.
- **`MockTTSProvider`**: Headless provider for test fixtures and server logs.
- **`CloudTTSProvider`**: Cloud TTS engines (ElevenLabs, OpenAI TTS, etc.).
