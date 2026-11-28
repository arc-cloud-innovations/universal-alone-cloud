# Troubleshooting Guide

## 1. Port 8765 Conflict
If another process is using port 8765:
- The agent automatically falls back to port 8766.
- Check active listeners using: `lsof -i :8765`.

## 2. LaunchServices Error -10825
- Caused by targeting Darwin 28.0 SDK on macOS 14.
- Fix: Always pass `-target arm64-apple-macosx14.0` during compilation.

## 3. Wi-Fi Client Isolation
- If Android cannot connect to Mac IP, ensure both devices are on the same local Wi-Fi and router client isolation / guest mode is disabled.
- Alternatively, test using USB tethering or adb reverse port forwarding:
  `adb reverse tcp:8765 tcp:8765`
