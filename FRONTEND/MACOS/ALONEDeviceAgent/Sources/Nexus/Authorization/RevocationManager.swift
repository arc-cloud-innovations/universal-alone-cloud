import Foundation

public final class RevocationManager: Sendable {
    public static let shared = RevocationManager()

    private init() {}

    public func revokeAllAccess() {
        SessionManager.shared.revoke()
        PairingReplayGuard.shared.reset()
    }
}
