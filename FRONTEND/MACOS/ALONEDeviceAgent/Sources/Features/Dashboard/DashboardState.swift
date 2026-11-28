import Foundation

public struct DashboardState: Equatable, Sendable {
    public var deviceName: String
    public var deviceId: String
    public var status: ConnectionStatus
    public var trustedDeviceCount: Int
    public var activeBrainName: String?

    public init(
        deviceName: String,
        deviceId: String,
        status: ConnectionStatus,
        trustedDeviceCount: Int,
        activeBrainName: String?
    ) {
        self.deviceName = deviceName
        self.deviceId = deviceId
        self.status = status
        self.trustedDeviceCount = trustedDeviceCount
        self.activeBrainName = activeBrainName
    }
}
