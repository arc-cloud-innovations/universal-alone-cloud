import Foundation

public enum SessionState: Equatable, Sendable {
    case disconnected
    case pairingPendingApproval(String)
    case connected(brainName: String, fingerprint: String)
    case revoked
}

public final class SessionManager: ObservableObject, @unchecked Sendable {
    public static let shared = SessionManager()

    @Published public var state: SessionState = .disconnected
    @Published public var sessionToken: String?
    @Published public var grantedScopes: [String] = []
    @Published public var connectedBrainName: String?
    @Published public var connectedBrainFingerprint: String?

    private init() {
        restorePersistedSession()
    }

    public func restorePersistedSession() {
        if let token = KeychainSecureStorage.shared.get(key: SecureStorageKey.sessionToken),
           let scopes = KeychainSecureStorage.shared.get(key: SecureStorageKey.grantedScopes),
           let name = KeychainSecureStorage.shared.get(key: SecureStorageKey.brainName),
           let fp = KeychainSecureStorage.shared.get(key: SecureStorageKey.brainFingerprint) {
            self.sessionToken = token
            self.grantedScopes = scopes.split(separator: ",").map(String.init)
            self.connectedBrainName = name
            self.connectedBrainFingerprint = fp
            self.state = .connected(brainName: name, fingerprint: fp)
            ConnectionStateStore.shared.setConnected(brainName: name, fingerprint: fp, scopes: self.grantedScopes)
        }
    }

    public func establishSession(
        token: String,
        scopes: [String],
        brainName: String,
        brainFingerprint: String
    ) {
        _ = KeychainSecureStorage.shared.save(key: SecureStorageKey.sessionToken, value: token)
        _ = KeychainSecureStorage.shared.save(key: SecureStorageKey.grantedScopes, value: scopes.joined(separator: ","))
        _ = KeychainSecureStorage.shared.save(key: SecureStorageKey.brainName, value: brainName)
        _ = KeychainSecureStorage.shared.save(key: SecureStorageKey.brainFingerprint, value: brainFingerprint)

        let update = {
            self.sessionToken = token
            self.grantedScopes = scopes
            self.connectedBrainName = brainName
            self.connectedBrainFingerprint = brainFingerprint
            self.state = .connected(brainName: brainName, fingerprint: brainFingerprint)
            ConnectionStateStore.shared.setConnected(brainName: brainName, fingerprint: brainFingerprint, scopes: scopes)
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }

    public func disconnect() {
        let update = {
            self.state = .disconnected
            ConnectionStateStore.shared.setDisconnected()
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }

    public func revoke() {
        _ = KeychainSecureStorage.shared.delete(key: SecureStorageKey.sessionToken)
        _ = KeychainSecureStorage.shared.delete(key: SecureStorageKey.grantedScopes)
        _ = KeychainSecureStorage.shared.delete(key: SecureStorageKey.brainName)
        _ = KeychainSecureStorage.shared.delete(key: SecureStorageKey.brainFingerprint)

        let update = {
            self.sessionToken = nil
            self.grantedScopes = []
            self.connectedBrainName = nil
            self.connectedBrainFingerprint = nil
            self.state = .revoked
            ConnectionStateStore.shared.setRevoked()
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }
}
