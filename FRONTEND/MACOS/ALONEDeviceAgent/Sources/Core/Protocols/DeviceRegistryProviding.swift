import Foundation

public protocol DeviceRegistryProviding: AnyObject, Sendable {
    func getAllDevices() -> [TrustedDevice]
    func getDevice(id: String) -> TrustedDevice?
    func registerDevice(_ device: TrustedDevice)
    func revokeDevice(id: String) -> Bool
    func updateLastSeen(id: String)
}
