import Foundation

public struct TrustedDevice: Codable, Identifiable, Equatable, Sendable {
    public var id: String { deviceId }
    public let deviceId: String
    public let name: String
    public let platform: String
    public let fingerprint: String
    public let pairedAt: Int64
    public var lastSeenAt: Int64
    public var grantedScopes: [String]
    public var isRevoked: Bool

    public init(
        deviceId: String,
        name: String,
        platform: String,
        fingerprint: String,
        pairedAt: Int64,
        lastSeenAt: Int64,
        grantedScopes: [String],
        isRevoked: Bool = false
    ) {
        self.deviceId = deviceId
        self.name = name
        self.platform = platform
        self.fingerprint = fingerprint
        self.pairedAt = pairedAt
        self.lastSeenAt = lastSeenAt
        self.grantedScopes = grantedScopes
        self.isRevoked = isRevoked
    }
}
