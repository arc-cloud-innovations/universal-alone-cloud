import Foundation

public struct RevocationTests {
    public static func run() -> Bool {
        print("  - Running Integration: RevocationTests...")
        let sess = SessionManager.shared
        sess.establishSession(token: "test-active-token", scopes: ["mac.status"], brainName: "TestBrain", brainFingerprint: "SHA256:test")
        assert(sess.sessionToken == "test-active-token", "Token should be set")

        RevocationManager.shared.revokeAllAccess()
        assert(sess.sessionToken == nil, "Token must be nil after revocation")
        assert(sess.grantedScopes.isEmpty, "Scopes must be empty after revocation")
        assert(sess.state == .revoked, "Session state must be .revoked")
        print("    [PASSED] Integration: RevocationTests")
        return true
    }
}
