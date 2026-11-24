# Security Policy for ALONE

## Supported Versions

| Subsystem | Version Supported | Security Status |
| :--- | :--- | :--- |
| ALONE Backend & Engine | >= 1.0.0 | Supported |
| MODEL_1 (Foundation) | >= 1.0.0 | Supported |
| MODEL_2 (Device Control) | >= 1.0.0 | Supported |
| MODEL_3 (Stone Nexus) | >= 1.0.0 | Supported |
| Android Client | >= 1.0.0 | Supported |
| macOS Client & Agent | >= 1.0.0 | Supported |

## Zero-Trust Architecture

ALONE operates under a strict zero-trust security paradigm:
- **Device Authorization**: Mutual authentication via Ed25519 cryptographic key exchange and SHA-256 fingerprint verification.
- **Permission Scopes**: Fine-grained, default-deny capability access control.
- **High-Risk Guardrails**: System settings changes, shell executions, and broad file accesses require explicit interactive approval.
- **Credential Storage**: Sensitive tokens are stored exclusively in platform-native secure hardware storage (Keychain on macOS, Android Keystore on Android).

## Reporting a Vulnerability

If you discover a security vulnerability within ALONE:
1. Do **NOT** file a public GitHub issue.
2. Email full technical reproduction details to the security team at `security@alone-ai.internal`.
3. Provide details including: affected subsystem, attack vector, reproducer script, and proposed remediation.
4. The security response team will acknowledge your report within 48 hours.

