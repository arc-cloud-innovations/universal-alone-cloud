import Foundation

public struct ProtocolVersionValidator: Sendable {
    public static let supportedVersions = ["1.0", "1.0.0"]

    public static func isSupported(_ version: String) -> Bool {
        supportedVersions.contains(version.trimmingCharacters(in: .whitespacesAndNewlines))
    }
}
