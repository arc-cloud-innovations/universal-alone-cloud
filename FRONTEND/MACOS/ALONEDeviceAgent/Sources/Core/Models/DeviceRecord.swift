import Foundation

public struct DeviceRecord: Codable, Identifiable, Equatable, Sendable {
    public var id: String { deviceId }
    public let deviceId: String
    public let name: String
    public let model: String
    public let osVersion: String
    public let role: String // "CENTRAL_BRAIN" or "DEVICE_AGENT"
    public let isOnline: Bool

    public init(deviceId: String, name: String, model: String, osVersion: String, role: String, isOnline: Bool) {
        self.deviceId = deviceId
        self.name = name
        self.model = model
        self.osVersion = osVersion
        self.role = role
        self.isOnline = isOnline
    }
}
