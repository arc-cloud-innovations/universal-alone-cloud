import Foundation

public struct PairingInitiationRequest: Codable, Sendable {
    public let sessionId: String
    public let androidDeviceId: String
    public let androidNonce: String
    public let timestamp: Int64
}

public struct PairingConfirmationRequest: Codable, Sendable {
    public let sessionId: String
    public let sessionToken: String
    public let grantedScopes: [String]
    public let androidBrainName: String
    public let androidBrainFingerprint: String
}
