import Foundation

public struct CapabilityDefinition: Identifiable, Sendable {
    public var id: String { identifier }
    public let identifier: String
    public let name: String
    public let description: String
    public let requiredScope: String

    public init(identifier: String, name: String, description: String, requiredScope: String) {
        self.identifier = identifier
        self.name = name
        self.description = description
        self.requiredScope = requiredScope
    }
}
