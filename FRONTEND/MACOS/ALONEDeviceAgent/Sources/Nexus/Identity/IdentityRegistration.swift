import Foundation

public struct IdentityRegistration: Sendable {
    public static func createRegistrationProof(
        sessionId: String,
        androidNonce: String,
        identity: DeviceIdentityProviding
    ) -> [String: Any] {
        let timestamp = Int64(Date().timeIntervalSince1970 * 1000)
        let challenge = "\(sessionId):\(androidNonce):\(timestamp):\(identity.deviceId)"
        let signature = identity.sign(dataString: challenge)

        return [
            "protocolVersion": "1.0",
            "pairingId": sessionId,
            "pairingCode": "QR",
            "deviceId": identity.deviceId,
            "deviceName": identity.deviceName,
            "platform": identity.platform,
            "osVersion": identity.osVersion,
            "publicKey": identity.publicKeyBase64,
            "requestedScopes": [
                "device.status.read",
                "device.info.read",
                "app.launch",
                "mac.notify",
                "mac.clipboard.read",
                "device.action.execute"
            ],
            "timestamp": timestamp,
            "signature": signature
        ]
    }
}
