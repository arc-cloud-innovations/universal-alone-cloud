import Foundation
import Security

public struct IdentifierGenerator: Sendable {
    public static func generateSessionId() -> String {
        "sess-\(UUID().uuidString.prefix(8).lowercased())"
    }

    public static func generateNonce(byteCount: Int = 16) -> String {
        var bytes = [UInt8](repeating: 0, count: byteCount)
        _ = SecRandomCopyBytes(kSecRandomDefault, byteCount, &bytes)
        return bytes.map { String(format: "%02x", $0) }.joined()
    }
}
