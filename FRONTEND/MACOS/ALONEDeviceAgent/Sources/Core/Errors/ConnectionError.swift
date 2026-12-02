import Foundation

public enum ConnectionError: LocalizedError, Equatable, Sendable {
    case networkUnavailable
    case portUnavailable(Int)
    case peerUnreachable
    case timeout
    case tlsHandshakeFailed(String)
    case connectionClosed

    public var errorDescription: String? {
        switch self {
        case .networkUnavailable: return "Local network is unavailable."
        case .portUnavailable(let p): return "Network port \(p) is currently unavailable."
        case .peerUnreachable: return "Android ALONE Brain peer is unreachable on the local network."
        case .timeout: return "Connection timed out."
        case .tlsHandshakeFailed(let r): return "TLS Handshake failed: \(r)"
        case .connectionClosed: return "Connection was terminated by peer."
        }
    }
}
