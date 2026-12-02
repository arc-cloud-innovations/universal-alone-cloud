import Foundation
import AppKit
import IOKit.ps

public struct MacCapabilityProvider: Sendable {
    public static func getSystemStatus() -> [String: String] {
        var status: [String: String] = [:]
        status["platform"] = "macOS"
        status["osVersion"] = ProcessInfo.processInfo.operatingSystemVersionString
        status["hostName"] = ProcessInfo.processInfo.hostName
        status["uptimeSeconds"] = String(Int(ProcessInfo.processInfo.systemUptime))
        status["activeProcessors"] = String(ProcessInfo.processInfo.activeProcessorCount)

        // Read battery if available
        if let snapshot = IOPSCopyPowerSourcesInfo()?.takeRetainedValue(),
           let sources = IOPSCopyPowerSourcesList(snapshot)?.takeRetainedValue() as? [CFTypeRef] {
            for ps in sources {
                if let desc = IOPSGetPowerSourceDescription(snapshot, ps)?.takeUnretainedValue() as? [String: Any] {
                    if let cur = desc[kIOPSCurrentCapacityKey as String] as? Int,
                       let max = desc[kIOPSMaxCapacityKey as String] as? Int {
                        let pct = Int(Double(cur) / Double(max) * 100.0)
                        status["batteryPercent"] = "\(pct)%"
                    }
                    if let charging = desc[kIOPSIsChargingKey as String] as? Bool {
                        status["isCharging"] = charging ? "true" : "false"
                    }
                }
            }
        }
        return status
    }
}
