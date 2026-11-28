import Foundation

public struct MessageValidator: Sendable {
    public static func validateIncoming(data: Data) -> Bool {
        guard !data.isEmpty else { return false }
        return PayloadSizeValidator.isWithinOperationLimit(byteCount: data.count)
    }
}
