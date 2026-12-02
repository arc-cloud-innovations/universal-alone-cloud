# Device Pairing Security Whitepaper

**STONE Nexus 1.0 - Zero-Trust Device Coupling**  
*Universal Cloud Innovations Private Limited*

## Threat Model & Mitigations
1. **Replay Attacks**:
   - *Threat*: Eavesdropper captures QR code or HTTP request and replays it.
   - *Mitigation*: Cryptographic nonces generated with `SecRandomCopyBytes` and tracked in `PairingReplayGuard`. Nonces are single-use.
2. **Unauthorized Capability Escalation**:
   - *Threat*: Compromised client requests unauthorized actions (e.g. file read, notification hijack).
   - *Mitigation*: Capability enforcement strictly verifies session token and granted scopes. Missing scopes fail closed with `HTTP 403 Forbidden`.
3. **Man-In-The-Middle (MITM)**:
   - *Threat*: Intermediary intercepts network packets.
   - *Mitigation*: Mutual ECDSA P-256 challenge-response signing. Android verifies Mac public key signature over session and nonce before trust is conferred.
4. **Physical Device Tampering**:
   - *Threat*: Local user extracts private keys.
   - *Mitigation*: Private keys generated in Secure Enclave / Apple Keychain with `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
