import Foundation

public struct MacActionPolicy: Sendable {
    public static func isActionPermitted(capability: String, grantedScopes: [String]) -> Bool {
        let mappedCap = whenCapability(capability)
        guard let def = CapabilityCatalog.shared.find(by: mappedCap) else {
            return false
        }
        return grantedScopes.contains(def.requiredScope) || grantedScopes.contains(mappedCap) || grantedScopes.contains(capability)
    }

    private static func whenCapability(_ cap: String) -> String {
        switch cap {
        case "device.status.read": return "mac.status"
        case "device.info.read": return "mac.info"
        default: return cap
        }
    }
}
