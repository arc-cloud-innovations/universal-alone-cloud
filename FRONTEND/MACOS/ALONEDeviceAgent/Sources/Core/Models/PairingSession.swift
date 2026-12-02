import Foundation

public struct PairingSession: Codable, Equatable, Sendable {
    public let sessionId: String
    public let nonce: String
    public let createdAt: Int64
    public let expiresAt: Int64
    public var status: PairingStatus
    public var androidDeviceId: String?

    public init(
        sessionId: String,
        nonce: String,
        createdAt: Int64,
        expiresAt: Int64,
        status: PairingStatus = .displayingQR,
        androidDeviceId: String? = nil
    ) {
        self.sessionId = sessionId
        self.nonce = nonce
        self.createdAt = createdAt
        self.expiresAt = expiresAt
        self.status = status
        self.androidDeviceId = androidDeviceId
    }

    public var isExpired: Bool {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        return now >= expiresAt
    }

    public var remainingSeconds: Int {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let diff = expiresAt - now
        return max(0, Int(diff / 1000))
    }
}
