# ALONE - iOS Device Agent (Planned)

## Purpose
The iOS Device Agent connects ALONE Core to iOS / iPadOS / watchOS devices via a native Swift companion app and App Intents / Siri Shortcuts.

## Target Platform
- iOS 16.0+
- Swift / SwiftUI
- Frameworks: AppIntents, Speech, AVFoundation, UserNotifications

## Sandbox & Security Notice
iOS strictly enforces application sandboxing. The ALONE iOS agent will operate within Apple's privacy guidelines, requesting runtime authorizations for microphone, speech recognition, and notifications without claiming or attempting prohibited system root access.
