# STONE Nexus 1.0 Wire Protocol

## Endpoints

### 1. `GET /api/v1/nexus/status`
Returns Mac Agent availability and connection status.
- **Response**: `200 OK`
```json
{
  "deviceId": "mac-agent-c902b184",
  "deviceName": "MacBook-Air",
  "platform": "macOS",
  "osVersion": "14.5",
  "status": "ONLINE",
  "connectionStatus": "WAITING_FOR_PAIRING",
  "fingerprint": "SHA256:04f810aa883199bc",
  "protocolVersion": "1.0",
  "timestamp": 1791800000000
}
```

### 2. `POST /api/v1/nexus/pair`
Initiates pairing from Android ALONE Brain.
- **Request**:
```json
{
  "sessionId": "sess-9a4f-82b1-mac-4019",
  "androidDeviceId": "samsung-sm-a576b-99124",
  "androidNonce": "c71a80d5f19036b13e0192e210a47f99",
  "timestamp": 1791800000000
}
```
- **Response**: `200 OK`
```json
{
  "status": "PAIRING_REQUESTED",
  "proof": {
    "protocolVersion": "1.0",
    "pairingId": "sess-9a4f-82b1-mac-4019",
    "pairingCode": "QR",
    "deviceId": "mac-agent-c902b184",
    "deviceName": "MacBook-Air",
    "platform": "macOS",
    "osVersion": "14.5",
    "publicKey": "...",
    "requestedScopes": ["device.status.read", "mac.notify", "app.launch"],
    "timestamp": 1791800000100,
    "signature": "..."
  }
}
```

### 3. `POST /api/v1/nexus/pair/confirm`
Completes pairing after Android owner taps Approve.
- **Request**:
```json
{
  "sessionId": "sess-9a4f-82b1-mac-4019",
  "sessionToken": "tok-9f81a7b03c81e7d82",
  "grantedScopes": ["device.status.read", "mac.notify"],
  "androidBrainName": "Samsung SM-A576B",
  "androidBrainFingerprint": "SHA256:88192a00bc91"
}
```
- **Response**: `200 OK`
```json
{
  "status": "APPROVED",
  "message": "Connected"
}
```

### 4. `POST /api/v1/nexus/execute`
Executes an authorized capability. Requires `x-nexus-session-token` header.
- **Header**: `x-nexus-session-token: <token>`
- **Request**:
```json
{
  "operationId": "op-88192",
  "capability": "mac.notify",
  "parameters": {
    "title": "ALONE Brain Alert",
    "message": "Task complete on Android"
  }
}
```
- **Response**: `200 OK` (if scope granted) or `403 Forbidden` (if ungranted).
