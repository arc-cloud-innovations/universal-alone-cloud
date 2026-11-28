import Foundation

public struct CapabilityAvailability: Sendable {
    public static func isAvailable(capabilityId: String) -> Bool {
        switch capabilityId {
        case "mac.status", "mac.info", "mac.notify", "app.launch", "mac.clipboard.read":
            return true
        default:
            return false
        }
    }
}
