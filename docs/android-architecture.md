# ALONE Android Component Architecture

ALONE is built as a native Android voice assistant running as an active background service.

```text
┌──────────────────────────────────────┐
│             ALONE UI                 │
│ Voice Orb / Wave / Status            │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│         ASSISTANT MANAGER             │
│ State + Session Management            │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│       BACKGROUND ASSISTANT SERVICE    │
│ WakeWordService (Foreground Service)  │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│          WAKE WORD ENGINE             │
│ Local "Hey ALONE" Detection (16kHz)   │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│          SPEECH LAYER                 │
│ STT (SpeechRecognizer) + TTS         │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│          BRAIN GATEWAY LAYER         │
│ BrainGateway (Remote / LocalBrain)   │
│ StreamingBrain (Flow<String>)        │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│          ALONE BRAIN                 │
│ ModelRouter (Ollama / Mistral)       │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│       INTENT + ACTION PLANNER         │
│ Policy + Lockscreen Guard             │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│        ANDROID ACTION LAYER           │
│ Intents / APIs / Accessibility        │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│          ACTION VERIFIER              │
│ ActivityManager / Process Polling     │
└──────────────────┬───────────────────┘
                   ↓
┌──────────────────────────────────────┐
│              TTS                      │
│ Spoken Natural Response               │
└──────────────────────────────────────┘
```

## Layers

1. **Wake Word Engine**: Runs on-device audio capture via `AudioRecord` at 16kHz PCM. Analyzes acoustic energy & triggers on `"Hey ALONE"`. No cloud audio streaming occurs.
2. **Speech Layer**: Native Android `SpeechRecognizer` for command transcription and Android `TextToSpeech` for natural voice synthesis.
3. **Intelligence Layer**: Mistral AI queries via `MistralClient` constrained to structured JSON schema (`OPEN_APPLICATION`, `CLOSE_APPLICATION`, `SYSTEM_INFO`, `SEARCH_WEB`, `UNKNOWN`), falling back deterministically when offline.
4. **Action Execution & Verification**: `OpenAppAction` launches verified launcher intents and packages, and `ActionVerifier` checks application state before announcing completion.
