import Foundation

public enum SecurityError: LocalizedError, Equatable, Sendable {
    case keychainAccessFailed(String)
    case invalidSignature
    case capabilityForbidden(String)
    case sessionRevoked
    case sensitiveDataLeakPrevented

    public var errorDescription: String? {
        switch self {
        case .keychainAccessFailed(let r): return "Secure Keychain storage error: \(r)"
        case .invalidSignature: return "ECDSA P-256 digital signature verification failed."
        case .capabilityForbidden(let cap): return "Access Denied: Capability '\(cap)' is not authorized by Android ALONE Brain."
        case .sessionRevoked: return "Session has been explicitly revoked."
        case .sensitiveDataLeakPrevented: return "Sensitive credential logging prevented."
        }
    }
}
