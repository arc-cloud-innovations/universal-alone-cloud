# STONE Nexus 1.0 — QR Pairing Flow

## Sequence Diagram

```
Mac (Agent)                                      Android (ALONE Brain)
    |                                                      |
    | 1. Generates P-256 Key & Session (TTL 300s)          |
    | 2. Displays QR Code                                  |
    |                                                      |
    |                                 3. Owner scans QR   |
    |                                 4. Validates payload |
    |                                                      |
    | <----- POST /api/v1/nexus/pair --------------------- |
    |        (sessionId, androidDeviceId, androidNonce)    |
    |                                                      |
    | 5. Signs Challenge (Session + Nonce + Mac ID)        |
    | ------ 200 OK (Device Proof & Requested Scopes) ---> |
    |                                                      |
    |                                 6. Owner Reviews UI  |
    |                                    and Taps Approve  |
    |                                                      |
    | <----- POST /api/v1/nexus/pair/confirm ------------- |
    |        (sessionToken, grantedScopes, Brain ID)       |
    |                                                      |
    | 7. Saves Token & Registers Trusted Android Brain     |
    | ------ 200 OK (Connected) -------------------------> |
    |                                                      |
    | === Device Authorized & Active ===                   |
```
