# Wake Word Subsystem

The Wake Word Engine monitors audio input during the assistant's `IDLE` state.

## Default Wake Phrase
- `"Hey ALONE"`

## Responsibilities
1. Low power, continuous monitoring of audio frames.
2. Isolates the wake trigger from the ensuing command payload.
3. Notifies `SessionManager` on detection.
4. Triggers auditory confirmation: `"Yes, I'm here."`

## Pluggable Providers
- **`MockWakeProvider`**: Deterministic text and buffer scanning for development and unit testing.
- **`PorcupineWakeProvider`**: On-device Picovoice Porcupine neural wake-word engine.
