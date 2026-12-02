# ALONE Permission & Capability Model

ALONE enforces capability-based permission validation prior to any tool execution.

## Permission States
- `GRANTED`: Capability is available and authorized by the host system/user.
- `DENIED`: Capability is explicitly blocked or restricted.
- `REQUIRES_USER_ACTION`: Capability requires host operating system user intervention (e.g. macOS Accessibility or Screen Recording prompts).
- `UNKNOWN`: Permission state has not yet been probed.

## Tracked Capabilities
- `microphone`
- `filesystem`
- `terminal`
- `application_control`
- `screen_control`
- `keyboard`
- `mouse`
- `notifications`
- `camera`
