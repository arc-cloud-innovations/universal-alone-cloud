import Foundation

public final class PairingReplayGuard: @unchecked Sendable {
    public static let shared = PairingReplayGuard()
    private var consumedNonces = Set<String>()
    private let lock = NSLock()

    private init() {}

    public func markNonceConsumed(_ nonce: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if consumedNonces.contains(nonce) {
            return false // Replay detected!
        }
        consumedNonces.insert(nonce)
        return true
    }

    public func isNonceConsumed(_ nonce: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return consumedNonces.contains(nonce)
    }

    public func reset() {
        lock.lock()
        defer { lock.unlock() }
        consumedNonces.removeAll()
    }
}
