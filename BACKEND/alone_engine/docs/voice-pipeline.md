# Voice Pipeline & Wake Word Architecture

## Overview
ALONE supports hands-free voice interaction through decoupled Speech-to-Text (STT), Text-to-Speech (TTS), and Wake Detection interfaces.

```
Microphone Input
       │
       ▼
+-------------------------+
| Wake Detector Interface | <─── Porcupine / MockDetector
+------------+------------+
             │ "Hey ALONE"
             ▼
+-------------------------+
| Session Manager (Active)|
+------------+------------+
             │ Audio stream
             ▼
+-------------------------+
|    Speech-to-Text       | <─── Whisper / Local STT
+------------+------------+
             │ Transcript
             ▼
+-------------------------+
| ALONE Core & Agent Loop |
+------------+------------+
             │ Verified Result
             ▼
+-------------------------+
|     Text-to-Speech      | <─── macOS Say / ElevenLabs / Mock
+-------------------------+
             │
             ▼
Audio Output / Speaker
```

## Wake Word Detection
- Primary activation: `"Hey ALONE"`
- Sleep phrase: `"ALONE, go to sleep"`
- Continuous session: No re-triggering needed while session is active.
