import Foundation

public struct CapabilityCatalog: Sendable {
    public static let shared = CapabilityCatalog()

    public let allCapabilities: [CapabilityDefinition] = [
        CapabilityDefinition(
            identifier: "mac.status",
            name: "Device Status",
            description: "Read Mac battery, system memory, and uptime",
            requiredScope: "device.status.read"
        ),
        CapabilityDefinition(
            identifier: "mac.info",
            name: "System Information",
            description: "Read Mac hardware model and macOS version",
            requiredScope: "device.info.read"
        ),
        CapabilityDefinition(
            identifier: "mac.notify",
            name: "Send Notification",
            description: "Display an authorized notification banner from Android ALONE Brain",
            requiredScope: "mac.notify"
        ),
        CapabilityDefinition(
            identifier: "app.launch",
            name: "Launch Application",
            description: "Launch an approved application on this Mac",
            requiredScope: "app.launch"
        ),
        CapabilityDefinition(
            identifier: "mac.clipboard.read",
            name: "Read Clipboard",
            description: "Read the current clipboard text string",
            requiredScope: "mac.clipboard.read"
        )
    ]

    public func find(by identifier: String) -> CapabilityDefinition? {
        allCapabilities.first { $0.identifier == identifier }
    }
}
