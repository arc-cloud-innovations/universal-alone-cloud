import Foundation

public struct SessionExpiryManager: Sendable {
    public static let sessionIdleTimeoutSeconds: Int64 = 86400 * 7 // 7 days active token TTL

    public static func isExpired(lastActiveAt: Int64) -> Bool {
        let diff = DateProvider.currentTimestampMillis() - lastActiveAt
        return diff > (sessionIdleTimeoutSeconds * 1000)
    }
}
