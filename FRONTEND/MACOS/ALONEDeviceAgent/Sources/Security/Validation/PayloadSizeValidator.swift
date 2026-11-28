import Foundation

public struct PayloadSizeValidator: Sendable {
    public static let maxPairingPayloadBytes = 64 * 1024 // 64 KB
    public static let maxOperationPayloadBytes = 1024 * 1024 // 1 MB

    public static func isWithinPairingLimit(byteCount: Int) -> Bool {
        byteCount <= maxPairingPayloadBytes
    }

    public static func isWithinOperationLimit(byteCount: Int) -> Bool {
        byteCount <= maxOperationPayloadBytes
    }
}
