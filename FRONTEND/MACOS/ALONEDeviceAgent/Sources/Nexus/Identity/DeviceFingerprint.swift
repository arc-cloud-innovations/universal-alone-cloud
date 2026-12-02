import Foundation

public struct DeviceFingerprint: Sendable {
    public static func format(raw: String) -> String {
        raw.hasPrefix("SHA256:") ? raw : "SHA256:\(raw)"
    }
}
