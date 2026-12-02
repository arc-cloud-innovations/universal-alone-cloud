# ALONE Development Roadmap

## Phase 1: Desktop Foundation (Current MVP) - Complete
- [x] Decoupled Core and Device Agent architecture
- [x] Continuous session state machine with single wake activation
- [x] macOS Darwin desktop agent (system, apps, files, terminal)
- [x] Deterministic command routing & intent detection
- [x] Plan-Execute-Observe-Verify feedback loop
- [x] SQLite persistence for turns, actions, and memories
- [x] Interactive CLI with `--text` and `--voice` entry points
- [x] Localhost FastAPI service

## Phase 2: Live Multimodal & Local Voice
- [ ] On-device whisper.cpp / faster-whisper real-time streaming STT
- [ ] Piper / Kokoro high-quality local neural TTS
- [ ] OpenWakeWord / Porcupine real microphone continuous stream integration
- [ ] Window focus & GUI accessibility automation via macOS Accessibility API

## Phase 3: Cross-Platform Expansion
- [ ] Windows 11 Native Device Agent (Win32 & PowerShell bridge)
- [ ] Linux desktop agent (DBus / systemd integration)
- [ ] Mobile companion protocol (mTLS / local network discovery)
- [ ] Android & iOS Companion clients
