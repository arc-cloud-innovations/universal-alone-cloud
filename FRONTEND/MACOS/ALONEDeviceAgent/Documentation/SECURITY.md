# STONE Nexus 1.0 — Security Specification

## 1. Cryptographic Primitives
- **Algorithm**: ECDSA on curve NIST P-256 (secp256r1) with SHA-256 digest.
- **Hardware Enclave**: Private keys stored in Apple Keychain using `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`.
- **Nonces**: Cryptographically generated 16-byte random values via `SecRandomCopyBytes`.

## 2. Attack Mitigations
1. **QR Replay Attacks**:
   - Pairing invitations include an ephemeral `sessionId`, `nonce`, and `expiresAt` (300 seconds TTL).
   - Once a nonce is verified during initiation, `PairingReplayGuard` marks it consumed. Any subsequent request with the same nonce is rejected.
2. **Eavesdropping**:
   - The QR code contains NO private keys, passwords, or persistent authorization tokens.
   - It acts purely as a connection invitation.
3. **Privilege Escalation**:
   - Default-Deny: Android Brain issues an explicit array of `grantedScopes`.
   - Every operation received by Mac Agent is evaluated against `grantedScopes`. Any ungranted or unknown capability fails immediately with HTTP 403 Forbidden.
4. **Credential Revocation**:
   - Calling `/api/v1/nexus/revoke` or invoking Revoke from the Connected Devices dashboard immediately deletes session tokens from Keychain and disconnects the peer.
