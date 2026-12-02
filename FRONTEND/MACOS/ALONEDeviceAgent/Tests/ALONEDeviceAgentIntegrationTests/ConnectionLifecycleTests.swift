import Foundation

public struct ConnectionLifecycleTests {
    public static func run() -> Bool {
        print("  - Running Integration: ConnectionLifecycleTests...")
        let connStore = ConnectionStateStore.shared
        connStore.setConnected(brainName: "Samsung Galaxy SM-A576B", fingerprint: "SHA256:11223344", scopes: ["mac.status", "mac.notify"])
        assert(connStore.status.isConnected, "Status must be connected")

        ConnectionLifecycleManager.shared.onConnectionLost()
        assert(connStore.status == .disconnected, "Status must be disconnected after connection loss")
        print("    [PASSED] Integration: ConnectionLifecycleTests")
        return true
    }
}
