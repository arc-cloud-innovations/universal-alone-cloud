import Foundation

public final class AppClock: Sendable {
    public static let shared = AppClock()
    public func now() -> Date { Date() }
    public func nowMillis() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000)
    }
}
