import Foundation

public final class PairingSessionManager: PairingManaging, @unchecked Sendable {
    public static let shared = PairingSessionManager()

    public private(set) var activeSession: PairingSession?
    private let lock = NSLock()

    private init() {}

    public func createPairingSession() -> PairingSession {
        lock.lock()
        defer { lock.unlock() }

        let now = DateProvider.currentTimestampMillis()
        let expires = PairingExpiryManager.computeExpiry(from: now)
        let session = PairingSession(
            sessionId: IdentifierGenerator.generateSessionId(),
            nonce: IdentifierGenerator.generateNonce(),
            createdAt: now,
            expiresAt: expires,
            status: .displayingQR
        )
        self.activeSession = session
        return session
    }

    public func cancelPairingSession() {
        lock.lock()
        defer { lock.unlock() }
        self.activeSession = nil
    }

    public func validateNonce(_ nonce: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let active = activeSession, active.nonce == nonce else {
            return false
        }
        return PairingReplayGuard.shared.markNonceConsumed(nonce)
    }

    public func updateStatus(_ status: PairingStatus, androidDeviceId: String? = nil) {
        lock.lock()
        defer { lock.unlock() }
        guard var s = activeSession else { return }
        s.status = status
        if let d = androidDeviceId {
            s.androidDeviceId = d
        }
        self.activeSession = s
    }
}
