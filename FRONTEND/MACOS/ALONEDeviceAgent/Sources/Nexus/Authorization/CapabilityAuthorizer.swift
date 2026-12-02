import Foundation

public struct CapabilityAuthorizer: Sendable {
    public static func isAuthorized(capability: String, scopes: [String]) -> Bool {
        MacActionPolicy.isActionPermitted(capability: capability, grantedScopes: scopes)
    }
}
