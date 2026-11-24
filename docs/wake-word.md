# Local Wake Word Engine

ALONE features a privacy-preserving wake word architecture.

## Trigger Phrase
```text
"Hey ALONE"
```

## Operation
1. The background service (`WakeWordService`) streams local microphone audio into 16kHz 16-bit PCM buffers using `AudioRecord`.
2. Audio is analyzed in-memory. Zero audio packets are transmitted across the network while waiting for the trigger.
3. Upon trigger detection:
   - A cooldown timer (2.5 seconds) prevents duplicate activations.
   - Assistant transitions to `SPEAKING` state and says `"Hi sir."`.
   - Android `SpeechRecognizer` begins capturing the command.
