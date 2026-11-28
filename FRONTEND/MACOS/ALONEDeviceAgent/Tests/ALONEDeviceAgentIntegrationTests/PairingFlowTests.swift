import Foundation

public struct PairingFlowTests {
    public static func run() -> Bool {
        print("  - Running Integration: PairingFlowTests...")
        let session = PairingSessionManager.shared.createPairingSession()
        assert(!session.sessionId.isEmpty, "Session ID should be non-empty")
        assert(session.remainingSeconds > 0, "Remaining seconds should be positive")

        // Nonce validation
        let valid = PairingSessionManager.shared.validateNonce(session.nonce)
        assert(valid == true, "Session nonce should validate successfully")

        // Replay of same nonce must fail
        let replay = PairingSessionManager.shared.validateNonce(session.nonce)
        assert(replay == false, "Replay of same nonce must fail")

        PairingSessionManager.shared.cancelPairingSession()
        assert(PairingSessionManager.shared.activeSession == nil, "Active session should be nil after cancellation")
        print("    [PASSED] Integration: PairingFlowTests")
        return true
    }
}
