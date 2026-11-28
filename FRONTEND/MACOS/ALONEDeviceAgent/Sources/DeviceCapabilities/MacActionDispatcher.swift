import Foundation
import AppKit
import UserNotifications

public final class MacActionDispatcher: @unchecked Sendable {
    public static let shared = MacActionDispatcher()

    private init() {}

    public func execute(
        operationId: String,
        capability: String,
        parameters: [String: String]?,
        grantedScopes: [String]
    ) -> MacActionResult {
        // Enforce Default-Deny Policy
        guard MacActionPolicy.isActionPermitted(capability: capability, grantedScopes: grantedScopes) else {
            return MacActionResult(
                operationId: operationId,
                success: false,
                result: nil,
                error: "Forbidden: Capability '\(capability)' not in granted scopes: \(grantedScopes)"
            )
        }

        switch capability {
        case "mac.status", "device.status.read":
            let status = MacCapabilityProvider.getSystemStatus()
            return MacActionResult(operationId: operationId, success: true, result: status, error: nil)

        case "mac.info", "device.info.read":
            let info: [String: String] = [
                "deviceModel": "Apple Silicon Mac",
                "osVersion": ProcessInfo.processInfo.operatingSystemVersionString,
                "agentName": "ALONE Device Agent",
                "vendor": "UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED"
            ]
            return MacActionResult(operationId: operationId, success: true, result: info, error: nil)

        case "mac.notify":
            let title = parameters?["title"] ?? "ALONE Notification"
            let message = parameters?["message"] ?? "Notification from ALONE Android Brain"
            DispatchQueue.main.async {
                let center = UNUserNotificationCenter.current()
                center.requestAuthorization(options: [.alert, .sound]) { _, _ in
                    let content = UNMutableNotificationContent()
                    content.title = title
                    content.body = message
                    let req = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil)
                    center.add(req, withCompletionHandler: nil)
                }
            }
            return MacActionResult(operationId: operationId, success: true, result: ["delivered": "true"], error: nil)

        case "app.launch":
            let appName = parameters?["appName"] ?? ""
            guard !appName.isEmpty else {
                return MacActionResult(operationId: operationId, success: false, result: nil, error: "Missing appName parameter")
            }
            if let url = NSWorkspace.shared.urlForApplication(withBundleIdentifier: appName) {
                NSWorkspace.shared.openApplication(at: url, configuration: NSWorkspace.OpenConfiguration(), completionHandler: nil)
                return MacActionResult(operationId: operationId, success: true, result: ["launched": appName], error: nil)
            } else {
                return MacActionResult(operationId: operationId, success: false, result: nil, error: "Application bundle '\(appName)' not found")
            }

        case "mac.clipboard.read":
            let str = NSPasteboard.general.string(forType: .string) ?? ""
            return MacActionResult(operationId: operationId, success: true, result: ["clipboardText": str], error: nil)

        default:
            return MacActionResult(operationId: operationId, success: false, result: nil, error: "Unsupported capability: \(capability)")
        }
    }
}
