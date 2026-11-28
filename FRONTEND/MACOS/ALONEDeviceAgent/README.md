# ALONE Device Agent (macOS)

**UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED**

A native SwiftUI macOS device agent for the ALONE ecosystem, providing secure cross-device pairing and guarded capability execution with Android ALONE Brain via STONE Nexus 1.0.

## Key Features
- **Native SwiftUI Dashboard**: High-performance dashboard displaying real connection, pairing, and system states.
- **Asymmetric Ephemeral QR Pairing**: Generates real QR codes with 300-second TTL and cryptographic replay protection for Android ALONE Brain to scan.
- **Trusted Device Registry**: Manages paired devices, disconnects, and permanent revocations.
- **Default-Deny Capability Architecture**: Enforces permission scopes on all remote device actions (`mac.status`, `mac.notify`, `app.launch`).
- **Hardware-Backed Cryptography**: Uses Apple Keychain and CryptoKit ECDSA P-256 digital signatures.
