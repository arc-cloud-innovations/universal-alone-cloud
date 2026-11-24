# Voice Engine Architecture

ALONE operates primarily as a hands-free personal voice assistant designed for low-latency background execution.

## Voice Loop Pipeline
1. **Audio Capture**: Microphone input stream continuously fed to the active detector.
2. **Wake Detection**: Keyword spotter checks for "Hey ALONE".
3. **Session Activation**: Continuous session starts; ALONE announces "Yes, I'm here."
4. **Speech-to-Text (STT)**: User natural language speech transcribed to text.
5. **Command Understanding & Planning**: Intent classifier and AI router map utterance to a registered tool.
6. **Capability & Security Verification**: Tool capabilities and permissions checked.
7. **Action Execution**: Operating system action performed by platform agent.
8. **Verification**: Observer compares pre- and post-state to confirm the real OS modification.
9. **Text-to-Speech (TTS)**: Outcome synthesized to audio speaker.
10. **Continuous Listening**: Session remains ACTIVE and LISTENING for the next command without re-triggering the wake phrase until "ALONE, go to sleep" is commanded.
