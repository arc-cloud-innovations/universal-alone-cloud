import Foundation

public enum ALONEError: LocalizedError, Equatable, Sendable {
    case identityFailure(String)
    case pairingFailure(String)
    case transportFailure(String)
    case unauthorized(String)
    case securityViolation(String)
    case unknown(String)

    public var errorDescription: String? {
        switch self {
        case .identityFailure(let msg): return "Device Identity Error: \(msg)"
        case .pairingFailure(let msg): return "Pairing Error: \(msg)"
        case .transportFailure(let msg): return "Transport Error: \(msg)"
        case .unauthorized(let msg): return "Authorization Error: \(msg)"
        case .securityViolation(let msg): return "Security Violation: \(msg)"
        case .unknown(let msg): return "Unexpected Error: \(msg)"
        }
    }
}
