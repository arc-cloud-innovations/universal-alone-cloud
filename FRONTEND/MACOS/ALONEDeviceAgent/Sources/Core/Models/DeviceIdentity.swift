import Foundation

public struct DeviceIdentityModel: Codable, Equatable, Sendable {
    public let deviceId: String
    public let deviceName: String
    public let platform: String
    public let osVersion: String
    public let publicKeyBase64: String
    public let fingerprint: String
    public let createdAt: Int64

    public init(
        deviceId: String,
        deviceName: String,
        platform: String,
        osVersion: String,
        publicKeyBase64: String,
        fingerprint: String,
        createdAt: Int64
    ) {
        self.deviceId = deviceId
        self.deviceName = deviceName
        self.platform = platform
        self.osVersion = osVersion
        self.publicKeyBase64 = publicKeyBase64
        self.fingerprint = fingerprint
        self.createdAt = createdAt
    }
}
