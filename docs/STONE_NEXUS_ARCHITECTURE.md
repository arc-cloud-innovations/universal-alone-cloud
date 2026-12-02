# STONE Nexus Architecture

**Company**: UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED  
**Product**: ALONE Ecosystem  
**Component**: STONE Nexus 1.0 Architecture

## 1. Architectural Philosophy
STONE Nexus 1.0 establishes an asymmetric, hub-and-spoke multi-device topology where:
- **Central Authority**: Android ALONE Brain is the supreme coordinator, user interface, and authorization engine.
- **Device Agents**: Platform-native agents (e.g., ALONE Device Agent for macOS) act as controlled endpoints exposing guarded capabilities.
- **Intelligence System**: STONE intelligence and reasoning orchestrates multi-agent tasks through STONE Control.
- **Secure Transport Layer**: STONE Nexus establishes zero-trust encrypted, authenticated sessions between the Brain and Agents.

```
[ Android ALONE Brain ]  <--- (Central Authority: Pairing Approval & Intelligence)
       |
       |  STONE Nexus 1.0 (TLS / Mutual Auth / Nonces / Scopes)
       v
[ ALONE Device Agent for macOS ]
       |-- Device Identity (ECDSA P-256 Keypair in Apple Keychain)
       |-- Pairing Coordinator (Dynamic Ephemeral QR Generator, TTL 300s)
       |-- Local Transport (NWListener Server, port 8765)
       |-- Capability Authorizer (Default-Deny Scopes)
       `-- Mac Action Dispatcher (Native System APIs)
```

## 2. Security Separation
1. **No Shared Secrets in QR**: The QR code only carries session ID, nonce, Mac device ID, and local endpoints.
2. **Ephemeral Sessions**: Unpaired sessions expire after 5 minutes.
3. **Session Revocation**: A disconnected or revoked session immediately invalidates tokens in both memory and Keychain.
