import Foundation

public final class TrustedDeviceRegistry: DeviceRegistryProviding, ObservableObject, @unchecked Sendable {
    public static let shared = TrustedDeviceRegistry()

    @Published public private(set) var devices: [TrustedDevice] = []
    private let lock = NSLock()

    private init() {
        self.devices = DeviceRegistryRepository.fetchDevices()
    }

    public func getAllDevices() -> [TrustedDevice] {
        lock.lock()
        defer { lock.unlock() }
        return devices
    }

    public func getDevice(id: String) -> TrustedDevice? {
        lock.lock()
        defer { lock.unlock() }
        return devices.first { $0.deviceId == id }
    }

    public func registerDevice(_ device: TrustedDevice) {
        lock.lock()
        defer { lock.unlock() }
        var current = devices.filter { $0.deviceId != device.deviceId }
        current.append(device)
        self.devices = current
        DeviceRegistryRepository.persistDevices(current)
    }

    public func revokeDevice(id: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let index = devices.firstIndex(where: { $0.deviceId == id }) else { return false }
        var dev = devices[index]
        dev.isRevoked = true
        devices[index] = dev
        DeviceRegistryRepository.persistDevices(devices)
        RevocationManager.shared.revokeAllAccess()
        return true
    }

    public func updateLastSeen(id: String) {
        lock.lock()
        defer { lock.unlock() }
        guard let index = devices.firstIndex(where: { $0.deviceId == id }) else { return }
        devices[index].lastSeenAt = DateProvider.currentTimestampMillis()
        DeviceRegistryRepository.persistDevices(devices)
    }
}
