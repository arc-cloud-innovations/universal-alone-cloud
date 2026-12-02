# Android ALONE Brain Integration Guide

## Components in Android Repository (`frontend/android`)
- **`NexusQrScannerScreen.kt`**: Live CameraX + ML Kit scanner screen. Scans the Mac QR payload.
- **`StoneNexusClient.kt`**: Client that performs HTTP handshake to Mac Agent on port 8765.
- **`NexusDeviceApprovalScreen.kt`**: Dialog presenting Mac device proof, signature verification, and requested capability scopes to the user for explicit Approval.
- **`DeviceConnectScreen.kt`**: Dashboard of paired devices and status.
- **`TrustedDeviceRegistry.kt`**: Persistent registry of trusted Mac agents on Android.
- **`AloneToolRegistry.kt`**: Exposes remote Mac actions as STONE tools (`mac_get_status`, `mac_send_notification`, `mac_launch_app`).

## Verifying Android to Mac Connection
1. Launch ALONE Device Agent on macOS. Navigate to "QR Code / Pair".
2. Open ALONE Android App. Tap "Scan QR" / "Pair Device".
3. Point phone camera at Mac screen.
4. Android parses JSON payload, invokes `/api/v1/nexus/pair`, displays Approval sheet.
5. Tap "Approve". Android sends `/api/v1/nexus/pair/confirm`.
6. Both devices immediately switch to "Connected" status.
