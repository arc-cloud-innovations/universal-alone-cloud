import Foundation
import CryptoKit

public struct CryptoProvider: Sendable {
    public static func generatePrivateKey() -> P256.Signing.PrivateKey {
        P256.Signing.PrivateKey()
    }

    public static func loadPrivateKey(rawPEMOrBase64: String) -> P256.Signing.PrivateKey? {
        if let data = Data(base64Encoded: rawPEMOrBase64) {
            return try? P256.Signing.PrivateKey(rawRepresentation: data)
        }
        return nil
    }

    public static func exportRawPrivateKey(_ key: P256.Signing.PrivateKey) -> String {
        key.rawRepresentation.base64EncodedString()
    }

    public static func exportPublicKeyBase64(_ key: P256.Signing.PublicKey) -> String {
        key.derRepresentation.base64EncodedString()
    }

    public static func computeFingerprint(for publicKeyBase64: String) -> String {
        guard let data = Data(base64Encoded: publicKeyBase64) else {
            return "SHA256:unknown"
        }
        let digest = SHA256.hash(data: data)
        let hex = digest.compactMap { String(format: "%02x", $0) }.joined()
        return "SHA256:\(hex.prefix(16))"
    }

    public static func sign(data: Data, with privateKey: P256.Signing.PrivateKey) -> String {
        guard let signature = try? privateKey.signature(for: data) else {
            return ""
        }
        return signature.derRepresentation.base64EncodedString()
    }
}
