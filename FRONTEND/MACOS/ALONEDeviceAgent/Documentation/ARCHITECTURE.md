# ALONE Device Agent — Architecture Documentation

**Company**: UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED  
**Application**: ALONE Device Agent for macOS  
**System**: STONE Nexus 1.0  
**Target Platform**: macOS 14.0+ (Apple Silicon & Intel)

## 1. High-Level Architectural Model
The ALONE ecosystem follows a strict hub-and-spoke asymmetric device hierarchy:
- **Central Authority**: Android ALONE Brain (handles user interaction, pairing approval, AI reasoning, and credential issuance).
- **Controlled Agent**: macOS ALONE Device Agent (runs as a native SwiftUI client and background transport listener).
- **Security Fabric**: STONE Nexus 1.0 (zero-trust, hardware-backed keys, dynamic QR pairing, default-deny capability enforcement).

```
                      +-----------------------------+
                      |     Android ALONE Brain     |
                      |  (QR Scanner & Coordinator) |
                      +--------------+--------------+
                                     |
               STONE Nexus 1.0       | (HTTP / TLS / Port 8765)
           Mutual Cryptographic Auth |
                                     v
+--------------------------------------------------------------------+
|                  ALONE Device Agent (macOS Native)                 |
|                                                                    |
|  +--------------------+  +------------------+  +----------------+  |
|  |     UI Layer       |  |   Nexus Engine   |  |  Capabilities  |  |
|  | (SwiftUI Dashboard,|  | (Pairing, Auth,  |  | (Mac Status,   |  |
|  |  Pairing, Devices) |  |  Transport, Reg) |  |  Notify, Apps) |  |
|  +---------+----------+  +--------+---------+  +--------+-------+  |
|            |                      |                     |          |
|  +---------v----------------------v---------------------v-------+  |
|  |                 Core Models, State & Security                |  |
|  | (Apple Keychain, CryptoKit P-256 ECDSA, ConnectionStateStore)|  |
|  +--------------------------------------------------------------+  |
+--------------------------------------------------------------------+
```

## 2. Layer Responsibilities
- **`ALONEDeviceAgentApp/`**: Application lifecycle, dependency container, and SwiftUI entry point.
- **`Features/`**: User-facing views and observable view models (Dashboard, Pairing QR, Connected Devices, Settings, Activity).
- **`Core/`**: Immutable models, protocol contracts, error hierarchies, and observable state singletons.
- **`Nexus/`**: Network listener (`NWListener`), protocol serializer/deserializer, ephemeral session management, and peer verifier.
- **`Security/`**: Hardware-backed Apple Keychain storage, CryptoKit P-256 signature generation/verification, and data redactors.
- **`DeviceCapabilities/`**: Default-deny capability catalog, dispatching authorized operations only.
- **`Infrastructure/`**: Structured activity persistence and network logging.
