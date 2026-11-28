import Foundation

public struct DevicePermission: Codable, Identifiable, Equatable, Sendable {
    public var id: String { scope }
    public let scope: String
    public let title: String
    public let detail: String
    public var isGranted: Bool

    public init(scope: String, title: String, detail: String, isGranted: Bool) {
        self.scope = scope
        self.title = title
        self.detail = detail
        self.isGranted = isGranted
    }
}
