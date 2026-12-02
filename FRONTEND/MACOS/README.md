# macOS Frontend — ALONE Device Agent

## 1. Overview
The `macos/` directory contains the native Swift macOS client for the ALONE ecosystem (**ALONEDeviceAgent**). It integrates with macOS Accessibility APIs, AppleScript, system notifications, terminal automation, and Stone Nexus mesh networking.

## 2. Directory Structure
```
frontend/macos/
└── ALONEDeviceAgent/       # Swift Package & Application
    ├── Package.swift       # Swift package manager manifest
    ├── Sources/            # Native Swift sources (Nexus, DeviceCapabilities, UI, Networking)
    ├── Tests/              # XCTest unit and integration test suite
    ├── Documentation/      # Architecture guides & IPC protocol documentation
    └── ALONEDeviceAgent.app# Compiled macOS Application bundle
```

## 3. Key Capabilities
- **Cross-Device Pairing**: Instant QR-code and TLS pairing with the Android ALONE client.
- **Mac Control & Dispatch**: Executes system actions, app launches, browser controls, and shell tasks.
- **Menu Bar & Status Hub**: Lightweight ambient status indicator with real-time pairing telemetry.
