import Foundation

public struct DeviceRegistryRepository: Sendable {
    public static func fetchDevices() -> [TrustedDevice] {
        DeviceRegistryStore.shared.load()
    }

    public static func persistDevices(_ devices: [TrustedDevice]) {
        DeviceRegistryStore.shared.save(devices)
    }
}
