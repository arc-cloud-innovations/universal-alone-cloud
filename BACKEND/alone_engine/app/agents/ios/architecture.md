# iOS Agent Architecture

```
ALONE Core (Local Host / Personal Server)
           ▲
           │ Encrypted WebSocket / APNs Push Notifications
           ▼
ALONE iOS Companion (Swift Application)
├── Audio Session (AVAudioEngine + AVAudioSession Category)
├── Wake Word Detection (CoreML / Local buffer evaluation)
├── Speech-to-Text (Apple Speech Framework SFSpeechRecognizer)
├── App Intents & Shortcuts Engine
│   ├── OpenApplicationIntent
│   ├── QueryCalendarIntent
│   └── TriggerWorkflowIntent
├── Device Controller
│   ├── DeviceContextCollector (UIDevice, ProcessInfo, Battery monitoring)
│   └── SystemNotificationPoster (UNUserNotificationCenter)
└── Observer Engine
    └── URLScheme / Intent Response Status Check
```
