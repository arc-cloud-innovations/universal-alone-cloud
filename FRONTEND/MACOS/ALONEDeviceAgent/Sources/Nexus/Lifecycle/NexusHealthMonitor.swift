import Foundation

public struct NexusHealthMonitor: Sendable {
    public static func isHealthy() -> Bool {
        NetworkReachability.shared.isReachable
    }
}
