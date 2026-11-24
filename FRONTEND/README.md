# ALONE Frontend Architecture — Cross-Platform Client Ecosystem

## 1. Overview
The `frontend/` directory houses all client applications, presentation layers, user interfaces (UI), user experience resources (UX), and native platform agents within the ALONE ecosystem.

---

## 2. Platform Directory Structure

```
ALONE/frontend/
├── README.md               # Master Frontend Architecture documentation
│
├── android/                # Android Mobile Application & Presentation Layer
│   ├── ui/                 # Kotlin UI components, custom Canvas views, visualizers, theme tokens
│   ├── ux/                 # XML layouts, vector drawables, fonts, styles, accessibility configs
│   └── alone/              # Standalone Android Gradle Application project module
│
├── macos/                  # macOS Native Swift Desktop Agent (ALONEDeviceAgent)
│   └── ALONEDeviceAgent/   # Swift Package, Sources, Tests, Documentation, App Bundle
│
├── windows/                # Windows Native C++ / Win32 Desktop Client & Runner
│   ├── CMakeLists.txt      # Windows build configuration
│   └── runner/             # Win32 application entry point and window manager
│
└── linux/                  # Linux Desktop & Headless Daemon Client
    ├── CMakeLists.txt      # Linux native CMake build configuration
    └── runner/             # GTK/X11 application runner and main loop
```

---

## 3. Platform Responsibilities

| Platform | Role | Core Technologies | Primary Features |
|---|---|---|---|
| **Android** | Primary Mobile Client | Kotlin, Jetpack, Android Accessibility | Particle sphere orb, voice waveform, result card renderer, on-device gesture automation, camera QR scanner. |
| **macOS** | Desktop Host Agent | Swift, Cocoa, AppleScript, Security.framework | Cross-device pairing with Android, system action dispatch, terminal control, menu bar status monitor. |
| **Windows** | Desktop Client | C++, Win32, CMake | Native process automation, window positioning, system settings integration, Nexus mesh node. |
| **Linux** | Desktop & Server Daemon | C++, GTK/Wayland, D-Bus, systemd | D-Bus service hooks, headless automation, shell script dispatcher, local network discovery. |
