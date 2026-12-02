# Android Agent Architecture

```
ALONE Core (Daemon / Server / Local Host)
           ▲
           │ Encrypted WebSocket / gRPC / Local mTLS
           ▼
Android Device Agent Service
├── Wake Word Engine (On-Device Porcupine / TFLite)
├── Speech-to-Text (Android SpeechRecognizer / Whisper.tflite)
├── Capability Gateway (Runtime Permission Checks)
│   ├── RECORD_AUDIO
│   ├── READ_EXTERNAL_STORAGE / MANAGE_EXTERNAL_STORAGE
│   ├── NOTIFICATION_LISTENER
│   └── ACCESSIBILITY_SERVICE
├── Native Controllers
│   ├── IntentDispatcher (Launch apps, open URLs)
│   ├── TelephonyController (Call management with explicit user consent)
│   ├── MediaController (Audio playback / volume control)
│   └── NotificationController (Read & post notifications)
└── State Observer
    └── AccessibilityNodeInfo Parser (Verifies UI changes)
```
