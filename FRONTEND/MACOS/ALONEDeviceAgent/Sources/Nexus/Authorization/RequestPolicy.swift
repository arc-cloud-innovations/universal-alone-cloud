import Foundation

public struct RequestPolicy: Sendable {
    public static func validateRequest(headers: [String: String], bodySize: Int) -> SecurityError? {
        if !PayloadSizeValidator.isWithinOperationLimit(byteCount: bodySize) {
            return .capabilityForbidden("Payload exceeds maximum size")
        }
        return nil
    }
}
