import Foundation

public struct ConnectionStateTests {
    public static func run() -> Bool {
        print("  - Running ConnectionStateTests...")
        let store = ConnectionStateStore.shared
        store.setDisconnected()
        assert(store.status == .disconnected, "Status should be disconnected")

        store.setConnected(brainName: "ALONE Brain", fingerprint: "SHA256:abcd", scopes: ["mac.status"])
        assert(store.status == .connected, "Status should be connected")
        assert(store.connectedBrainName == "ALONE Brain", "Brain name should match")
        print("    [PASSED] ConnectionStateTests")
        return true
    }
}
