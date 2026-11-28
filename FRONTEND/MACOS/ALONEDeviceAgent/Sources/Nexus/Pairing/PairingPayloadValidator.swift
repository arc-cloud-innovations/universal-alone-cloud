import Foundation

public struct PairingPayloadValidator: Sendable {
    public static func validate(payload: PairingPayload) -> PairingError? {
        guard payload.protocolName == "STONE_NEXUS" else {
            return .unsupportedProtocolVersion(payload.protocolName)
        }
        guard ProtocolVersionValidator.isSupported(payload.version) else {
            return .unsupportedProtocolVersion(payload.version)
        }
        guard !PairingExpiryManager.isExpired(expiresAt: payload.expiresAt) else {
            return .sessionExpired
        }
        guard !payload.sessionId.isEmpty && !payload.nonce.isEmpty else {
            return .malformedPayload
        }
        guard !PairingReplayGuard.shared.isNonceConsumed(payload.nonce) else {
            return .replayDetected
        }
        return nil
    }
}
