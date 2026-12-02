import Foundation

public struct DeviceRegistryPersistence: Sendable {
    public static func load() -> [TrustedDevice] {
        DeviceRegistryStore.shared.load()
    }

    public static func save(_ devices: [TrustedDevice]) {
        DeviceRegistryStore.shared.save(devices)
    }
}
