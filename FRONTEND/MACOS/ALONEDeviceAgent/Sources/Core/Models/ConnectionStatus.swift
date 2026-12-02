import Foundation

public enum ConnectionStatus: String, Codable, Equatable, CaseIterable, Sendable {
    case disconnected = "DISCONNECTED"
    case waitingForPairing = "WAITING_FOR_PAIRING"
    case pairingRequested = "PAIRING_REQUESTED"
    case connecting = "CONNECTING"
    case connected = "CONNECTED"
    case connectionFailed = "CONNECTION_FAILED"
    case revoked = "REVOKED"

    public var displayName: String {
        switch self {
        case .disconnected: return "Disconnected"
        case .waitingForPairing: return "Ready for Pairing"
        case .pairingRequested: return "Pairing Requested"
        case .connecting: return "Connecting..."
        case .connected: return "Connected"
        case .connectionFailed: return "Connection Failed"
        case .revoked: return "Revoked"
        }
    }

    public var isConnected: Bool {
        self == .connected
    }
}
