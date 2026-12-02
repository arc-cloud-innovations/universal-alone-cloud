import Foundation
import CryptoKit

public struct SignatureVerifier: Sendable {
    public static func verify(
        data: Data,
        signatureBase64: String,
        publicKeyBase64: String
    ) -> Bool {
        guard let sigData = Data(base64Encoded: signatureBase64),
              let pubData = Data(base64Encoded: publicKeyBase64),
              let pubKey = (try? P256.Signing.PublicKey(derRepresentation: pubData)) ?? (try? P256.Signing.PublicKey(x963Representation: pubData)),
              let signature = try? P256.Signing.ECDSASignature(derRepresentation: sigData) else {
            return false
        }
        return pubKey.isValidSignature(signature, for: data)
    }
}
