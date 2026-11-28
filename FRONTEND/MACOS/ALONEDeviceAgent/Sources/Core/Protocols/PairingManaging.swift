import Foundation

public protocol PairingManaging: AnyObject, Sendable {
    var activeSession: PairingSession? { get }
    func createPairingSession() -> PairingSession
    func cancelPairingSession()
    func validateNonce(_ nonce: String) -> Bool
}
