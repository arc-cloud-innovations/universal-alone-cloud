import Foundation

public struct PeerIdentityVerifier: Sendable {
    public static func verifyPeerProof(
        proofData: Data,
        signature: String,
        publicKeyBase64: String
    ) -> Bool {
        SignatureVerifier.verify(data: proofData, signatureBase64: signature, publicKeyBase64: publicKeyBase64)
    }
}
