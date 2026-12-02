import Foundation

public final class HeartbeatManager: @unchecked Sendable {
    public static let shared = HeartbeatManager()
    private var timer: Timer?

    private init() {}

    public func startHeartbeat() {
        // Periodic heartbeat logic
    }

    public func stopHeartbeat() {
        timer?.invalidate()
        timer = nil
    }
}
