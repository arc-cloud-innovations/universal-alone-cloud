# STONE Nexus Cross-Device Roadmap

## Milestone 1: macOS Device Agent + Android ALONE Brain (Current)
- [x] Native SwiftUI macOS Dashboard & Status
- [x] Ephemeral QR code generation on macOS with TTL countdown
- [x] Android CameraX + ML Kit QR scanner integration
- [x] Cryptographic P-256 identity handshake and owner approval
- [x] Capability scopes (`mac.status`, `mac.notify`, `app.launch`)
- [x] Session lifecycle, disconnect, and revocation

## Milestone 2: Windows & Linux Agents
- Port STONE Nexus 1.0 agent core to Windows (WinUI/C#) and Linux (Rust/GTK).
- Support cross-subnet discovery via mDNS / DNS-SD and optional cloud relay.

## Milestone 3: Autonomous Multi-Device STONE Workflows
- STONE Brain multi-step orchestration (e.g. "Draft document on Android, open in Pages on Mac, compile project").
- End-to-end encrypted file streaming over Nexus Transport.
