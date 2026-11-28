import Foundation

public struct PermissionPolicy: Sendable {
    public static let standardScopes: [String: String] = [
        "device.status.read": "Read device battery, memory, and status",
        "device.info.read": "Read macOS version and hardware information",
        "mac.notify": "Deliver banner notifications on Mac screen",
        "app.launch": "Launch approved applications on Mac",
        "mac.clipboard.read": "Read text clipboard on Mac",
        "device.action.execute": "Execute authorized STONE device actions"
    ]

    public static func description(for scope: String) -> String {
        standardScopes[scope] ?? "Custom authorization scope"
    }
}
