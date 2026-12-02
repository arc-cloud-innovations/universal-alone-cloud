import Foundation

public final class PairingExpiryManager: @unchecked Sendable {
    public static let defaultTTLSeconds: Int64 = 300 // 5 minutes

    public static func computeExpiry(from startMillis: Int64 = DateProvider.currentTimestampMillis()) -> Int64 {
        startMillis + (defaultTTLSeconds * 1000)
    }

    public static func isExpired(expiresAt: Int64) -> Bool {
        DateProvider.currentTimestampMillis() >= expiresAt
    }

    public static func remainingSeconds(expiresAt: Int64) -> Int {
        let now = DateProvider.currentTimestampMillis()
        let diff = expiresAt - now
        return max(0, Int(diff / 1000))
    }
}
