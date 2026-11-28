import Foundation
import CryptoKit

public final class DeviceIdentityManager: DeviceIdentityProviding, @unchecked Sendable {
    public static let shared = DeviceIdentityManager()

    public let deviceId: String
    public let deviceName: String
    public let platform: String = "macOS"
    public let osVersion: String
    public let publicKeyBase64: String
    public let fingerprint: String
    public let createdAt: Int64

    private let privateKey: P256.Signing.PrivateKey

    private init() {
        let key = DeviceKeyManager.shared.getOrCreatePrivateKey()
        self.privateKey = key

        let pubBase64 = CryptoProvider.exportPublicKeyBase64(key.publicKey)
        self.publicKeyBase64 = pubBase64
        self.fingerprint = CryptoProvider.computeFingerprint(for: pubBase64)

        if let savedId = KeychainSecureStorage.shared.get(key: "alone_mac_device_id") {
            self.deviceId = savedId
        } else {
            let newId = "mac-agent-\(fingerprint.suffix(8).lowercased())"
            _ = KeychainSecureStorage.shared.save(key: "alone_mac_device_id", value: newId)
            self.deviceId = newId
        }

        self.deviceName = Host.current().localizedName ?? ProcessInfo.processInfo.hostName
        self.osVersion = ProcessInfo.processInfo.operatingSystemVersionString
        self.createdAt = Int64(Date().timeIntervalSince1970 * 1000)
    }

    public func sign(dataString: String) -> String {
        guard let data = dataString.data(using: .utf8) else { return "" }
        return CryptoProvider.sign(data: data, with: privateKey)
    }

    public func exportIdentity() -> DeviceIdentityModel {
        DeviceIdentityModel(
            deviceId: deviceId,
            deviceName: deviceName,
            platform: platform,
            osVersion: osVersion,
            publicKeyBase64: publicKeyBase64,
            fingerprint: fingerprint,
            createdAt: createdAt
        )
    }
}
