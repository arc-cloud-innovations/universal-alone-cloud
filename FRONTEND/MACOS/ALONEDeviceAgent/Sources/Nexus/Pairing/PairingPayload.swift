import Foundation

public struct PairingPayload: Codable, Equatable, Sendable {
    public let protocolName: String
    public let version: String
    public let deviceId: String
    public let deviceName: String
    public let platform: String
    public let sessionId: String
    public let nonce: String
    public let endpoints: [String]
    public let capabilities: [String]
    public let createdAt: Int64
    public let expiresAt: Int64

    enum CodingKeys: String, CodingKey {
        case protocolName = "protocol"
        case version
        case deviceId
        case deviceName
        case platform
        case sessionId
        case nonce
        case endpoints
        case capabilities
        case createdAt
        case expiresAt
    }

    public init(
        protocolName: String = "STONE_NEXUS",
        version: String = "1.0",
        deviceId: String,
        deviceName: String,
        platform: String = "macOS",
        sessionId: String,
        nonce: String,
        endpoints: [String],
        capabilities: [String],
        createdAt: Int64,
        expiresAt: Int64
    ) {
        self.protocolName = protocolName
        self.version = version
        self.deviceId = deviceId
        self.deviceName = deviceName
        self.platform = platform
        self.sessionId = sessionId
        self.nonce = nonce
        self.endpoints = endpoints
        self.capabilities = capabilities
        self.createdAt = createdAt
        self.expiresAt = expiresAt
    }

    public func toJsonString() -> String {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        guard let data = try? encoder.encode(self),
              let str = String(data: data, encoding: .utf8) else {
            return ""
        }
        return str
    }
}
