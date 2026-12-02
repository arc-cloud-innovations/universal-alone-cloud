import Foundation

public struct NexusSession: Codable, Equatable, Sendable {
    public let sessionId: String
    public let sessionToken: String
    public let grantedScopes: [String]
    public let brainName: String
    public let brainFingerprint: String
    public let createdAt: Int64
    public var lastActiveAt: Int64
    public var isRevoked: Bool

    public init(
        sessionId: String,
        sessionToken: String,
        grantedScopes: [String],
        brainName: String,
        brainFingerprint: String,
        createdAt: Int64 = DateProvider.currentTimestampMillis(),
        lastActiveAt: Int64 = DateProvider.currentTimestampMillis(),
        isRevoked: Bool = false
    ) {
        self.sessionId = sessionId
        self.sessionToken = sessionToken
        self.grantedScopes = grantedScopes
        self.brainName = brainName
        self.brainFingerprint = brainFingerprint
        self.createdAt = createdAt
        self.lastActiveAt = lastActiveAt
        self.isRevoked = isRevoked
    }
}
