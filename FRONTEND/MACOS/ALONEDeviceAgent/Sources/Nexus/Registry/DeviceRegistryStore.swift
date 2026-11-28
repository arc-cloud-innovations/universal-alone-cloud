import Foundation

public final class DeviceRegistryStore: @unchecked Sendable {
    public static let shared = DeviceRegistryStore()
    private let key = "nexus_trusted_devices_json"

    private init() {}

    public func load() -> [TrustedDevice] {
        guard let json = UserDefaults.standard.string(forKey: key),
              let data = json.data(using: .utf8),
              let list = try? JSONDecoder().decode([TrustedDevice].self, from: data) else {
            return []
        }
        return list
    }

    public func save(_ devices: [TrustedDevice]) {
        guard let data = try? JSONEncoder().encode(devices),
              let json = String(data: data, encoding: .utf8) else { return }
        UserDefaults.standard.set(json, forKey: key)
    }
}
