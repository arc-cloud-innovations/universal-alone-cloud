import Foundation
import Security

public struct SecureRandomProvider: Sendable {
    public static func generateRandomBytes(count: Int) -> Data {
        var bytes = [UInt8](repeating: 0, count: count)
        _ = SecRandomCopyBytes(kSecRandomDefault, count, &bytes)
        return Data(bytes)
    }

    public static func generateToken(length: Int = 32) -> String {
        let bytes = generateRandomBytes(count: length)
        return bytes.map { String(format: "%02x", $0) }.joined()
    }
}
