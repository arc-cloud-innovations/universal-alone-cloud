import Foundation

public struct PairingReplayGuardTests {
    public static func run() -> Bool {
        print("  - Running PairingReplayGuardTests...")
        let guardInstance = PairingReplayGuard.shared
        let testNonce = "nonce-replay-test-\(UUID().uuidString)"

        let first = guardInstance.markNonceConsumed(testNonce)
        assert(first == true, "First consumption of nonce should succeed")

        let second = guardInstance.markNonceConsumed(testNonce)
        assert(second == false, "Replay of same nonce must be detected and rejected")
        print("    [PASSED] PairingReplayGuardTests")
        return true
    }
}
