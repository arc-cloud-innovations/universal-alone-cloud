import Foundation

public final class ConnectionStateStore: ObservableObject, @unchecked Sendable {
    public static let shared = ConnectionStateStore()

    @Published public var status: ConnectionStatus = .waitingForPairing
    @Published public var connectedBrainName: String?
    @Published public var connectedBrainFingerprint: String?
    @Published public var activeSessionId: String?
    @Published public var grantedScopes: [String] = []

    private init() {}

    public func setConnected(brainName: String, fingerprint: String, scopes: [String]) {
        let update = {
            self.status = .connected
            self.connectedBrainName = brainName
            self.connectedBrainFingerprint = fingerprint
            self.grantedScopes = scopes
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }

    public func setDisconnected() {
        let update = {
            self.status = .disconnected
            self.connectedBrainName = nil
            self.connectedBrainFingerprint = nil
            self.grantedScopes = []
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }

    public func setRevoked() {
        let update = {
            self.status = .revoked
            self.connectedBrainName = nil
            self.connectedBrainFingerprint = nil
            self.grantedScopes = []
        }
        if Thread.isMainThread {
            update()
        } else {
            DispatchQueue.main.async(execute: update)
        }
    }
}
