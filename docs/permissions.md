# Android Permissions

ALONE only requests strictly necessary permissions required to operate hands-free and execute verified system actions.

| Permission | Purpose | User Justification |
|------------|---------|---------------------|
| `RECORD_AUDIO` | Local wake word monitoring and speech recognition | Capturing user voice commands |
| `FOREGROUND_SERVICE` | Background service execution | Keeping ALONE ready to listen when screen is off or app is in background |
| `FOREGROUND_SERVICE_MICROPHONE` | Required on Android 14+ (API 34+) | Microphone access from foreground service |
| `POST_NOTIFICATIONS` | Ongoing service notification | Android 13+ requirement for foreground service visibility |
| `INTERNET` | Mistral AI API communication | LLM intent extraction |
| `QUERY_ALL_PACKAGES` | Installed application lookup | Launching installed apps (YouTube, Chrome, Settings, Camera, Maps) |

No unnecessary storage, contact, or location permissions are requested.
