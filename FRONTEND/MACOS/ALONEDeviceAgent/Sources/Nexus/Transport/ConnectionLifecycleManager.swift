import Foundation

public final class ConnectionLifecycleManager: @unchecked Sendable {
    public static let shared = ConnectionLifecycleManager()

    private init() {}

    public func onConnectionEstablished(brainName: String, fingerprint: String, scopes: [String]) {
        ConnectionStateStore.shared.setConnected(brainName: brainName, fingerprint: fingerprint, scopes: scopes)
        HeartbeatManager.shared.startHeartbeat()
    }

    public func onConnectionLost() {
        ConnectionStateStore.shared.setDisconnected()
        HeartbeatManager.shared.stopHeartbeat()
    }
}
