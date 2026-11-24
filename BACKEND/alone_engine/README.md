# ALONE - Private Personal AI Operating Assistant (MVP 2)

> Inspired by Jarvis. Engineered for local privacy, persistent background execution, and verified device control.

ALONE is an autonomous operating assistant designed to live continuously in the background on the user's device, listen for a single activation phrase (**"Hey ALONE"**), maintain an active conversational voice session, and safely execute authorized system tasks across your device through dedicated device agents.

---

## What's New in MVP 2

- **Persistent Running Runtime**: The ALONE application never terminates automatically. Completed commands, silence, STT timeouts, or "ALONE, go to sleep" transition the active session back to `IDLE`, while the daemon process and wake listener remain continuously alive.
- **Supervisor & Automatic Recovery**: Subsystem monitoring for Wake Engine, Voice Engine, Core, AI, and Device Agent with self-healing restarts on transient failures.
- **Dedicated Provider Architectures**:
  - `app/voice/providers/stt_provider.py`: Pluggable `SpeechToTextProvider`
  - `app/voice/providers/tts_provider.py`: Pluggable `TextToSpeechProvider` (with non-blocking macOS `say` synthesis)
  - `app/wake/providers/`: Pluggable `BaseWakeProvider` and `WakeState` tracking
- **Expanded Command Catalog**: Added `Check my storage`, `Check my CPU`, `Close Chrome`, `Open VS Code`, and `Search my files`.
- **Daemon Lifecycle Controls**: `alone start`, `alone stop`, `alone restart`, `alone status` via PID management.
- **Expanded Test Suite**: 12 unit and integration tests across Wake, STT, TTS, Router, System, Security, and Voice Pipeline.

---

## Architecture Overview

```
ALONE PROCESS (Persistent Background Daemon)
│
├── Supervisor (Fault Tolerance & Automatic Component Recovery)
│
├── Wake Engine (Continuous Background Monitoring)
│   ├── detector.py
│   ├── wake_manager.py
│   ├── wake_state.py
│   └── providers/
│
├── Voice Engine
│   ├── audio.py
│   ├── voice_session.py
│   ├── speech_to_text.py & providers/stt_provider.py
│   └── text_to_speech.py & providers/tts_provider.py
│
├── Core
│   ├── assistant.py
│   ├── session_manager.py (IDLE <-> ACTIVE Continuous Turns)
│   ├── command_router.py & planner.py
│   ├── runtime.py (Persistent Service Loop)
│   └── state.py (9-State Machine)
│
├── AI Brain (Local Fallback Heuristics, OpenAI, Gemini, Anthropic)
├── Device Agent (macOS Native, Windows Scaffold, Android & iOS Specs)
├── Tools & Registry (11 Registered System & App Tools)
├── Security (CapabilityManager & Confirmation Gates)
├── Verification (Observer & Verifier)
└── Database & Memory (SQLite Turn Logs, Metrics, Long-Term Memory)
```

---

## Quick Start & Installation

### 1. Requirements
- Python 3.10+ (Tested on Python 3.13)
- macOS (arm64/x86_64) or Windows/Linux

### 2. Setup
```bash
make setup
# or manually:
source .venv/bin/activate
pip install -r requirements.txt
pip install -e .
```

---

## Running ALONE

### 1. Interactive Continuous Text Mode (Development)
```bash
alone start --text
# or
python scripts/start.py --text
```

### 2. Persistent Voice Mode
```bash
alone start --voice
```

### 3. Daemon Management
```bash
alone status
alone stop
alone restart
```

### 4. Hardware & Capability Diagnostics
```bash
alone system
alone capabilities
python scripts/system_check.py
```

### 5. Localhost API Server (binds to 127.0.0.1:8443)
```bash
alone start --api
```

---

## Core User Experience

```
User: "Hey ALONE"
ALONE: "Yes, I'm here."

User: "Check my RAM"
ALONE: "You are currently using 81.0% of RAM (3.4 GB used of 8.0 GB)."

User: "Check my storage"
ALONE: "Storage is 75.8% used (5.1 GB free of 228.3 GB)."

User: "Check my CPU"
ALONE: "CPU usage is 12.0% across 8 cores."

User: "Open Chrome"
ALONE: "Google Chrome is open."

User: "What applications are running?"
ALONE: "Running applications (4): ChatGPT, Electron, Finder, Google Chrome."

User: "ALONE, go to sleep"
ALONE: "Goodnight. I am going to sleep."

[ALONE remains running in background - Wake Listener remains active]

User: "Hey ALONE"
ALONE: "Yes, I'm here."
[New continuous session begins without restarting the process]
```

---

## Testing

Run all 12 unit and integration tests:
```bash
alone test
# or
pytest tests/ -v
```
