import Foundation

public struct DeviceCapabilityInfo: Codable, Identifiable, Equatable, Sendable {
    public var id: String { identifier }
    public let identifier: String
    public let name: String
    public let description: String
    public let requiredScope: String
    public let isAvailable: Bool

    public init(identifier: String, name: String, description: String, requiredScope: String, isAvailable: Bool) {
        self.identifier = identifier
        self.name = name
        self.description = description
        self.requiredScope = requiredScope
        self.isAvailable = isAvailable
    }
}
