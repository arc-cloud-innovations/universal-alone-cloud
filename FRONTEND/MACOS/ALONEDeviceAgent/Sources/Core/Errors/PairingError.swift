import Foundation

public enum PairingError: LocalizedError, Equatable, Sendable {
    case sessionExpired
    case replayDetected
    case malformedPayload
    case invalidNonce
    case unsupportedProtocolVersion(String)
    case ownerRejected
    case activeSessionConflict

    public var errorDescription: String? {
        switch self {
        case .sessionExpired: return "Pairing session expired. Generate a new QR code."
        case .replayDetected: return "Replay attack detected: Pairing nonce has already been consumed."
        case .malformedPayload: return "Malformed or corrupt pairing payload."
        case .invalidNonce: return "Invalid cryptographic challenge nonce."
        case .unsupportedProtocolVersion(let v): return "Unsupported STONE Nexus protocol version: \(v)"
        case .ownerRejected: return "Pairing request was declined by the Android ALONE Brain owner."
        case .activeSessionConflict: return "A pairing session is already active."
        }
    }
}
