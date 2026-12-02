import Foundation

public enum PairingResult: Equatable, Sendable {
    case success(sessionToken: String, grantedScopes: [String])
    case expired
    case replayDetected
    case rejected(reason: String)
    case error(String)
}
