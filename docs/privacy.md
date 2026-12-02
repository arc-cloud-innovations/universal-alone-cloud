# Privacy Model & Policy

1. **Before Wake Word**:
   - Audio is strictly processed in ephemeral RAM buffers.
   - Zero ambient room audio is transmitted to external cloud endpoints.
2. **After Wake Word ("Hey ALONE")**:
   - The user voice command is transcribed via Android SpeechRecognizer.
   - Only the transcribed text string is sent to the Brain API for intent parsing.
3. **No Audio Storage**:
   - Raw microphone recordings are never written to disk or persistently stored.

---

> [!NOTE]
> The full, Google Play Console-compliant Privacy Policy is located in [privacy_policy.md](file:///Users/revengecompany/AndroidStudioProjects/ARC%20CLOUD/alone/docs/privacy_policy.md) and [privacy_policy.html](file:///Users/revengecompany/AndroidStudioProjects/ARC%20CLOUD/alone/docs/privacy_policy.html).
