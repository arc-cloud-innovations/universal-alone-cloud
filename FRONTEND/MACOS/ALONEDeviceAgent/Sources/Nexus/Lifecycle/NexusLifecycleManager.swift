import Foundation

public final class NexusLifecycleManager: @unchecked Sendable {
    public static let shared = NexusLifecycleManager()

    private init() {}

    public func startServices() {
        do {
            try NexusTransport.shared.startListener(port: NexusConfiguration.defaultPort)
        } catch {
            print("[STONE Nexus 1.0] Failed to start on default port, trying fallback: \(error)")
            try? NexusTransport.shared.startListener(port: NexusConfiguration.fallbackPort)
        }
    }

    public func stopServices() {
        NexusTransport.shared.stopListener()
        HeartbeatManager.shared.stopHeartbeat()
    }
}
