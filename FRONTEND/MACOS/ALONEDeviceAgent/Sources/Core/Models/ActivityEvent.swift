import Foundation

public struct ActivityEvent: Codable, Identifiable, Equatable, Sendable {
    public let id: String
    public let timestamp: Int64
    public let type: String
    public let title: String
    public let details: String
    public let isSecurityRelevant: Bool

    public init(
        id: String = UUID().uuidString,
        timestamp: Int64 = Int64(Date().timeIntervalSince1970 * 1000),
        type: String,
        title: String,
        details: String,
        isSecurityRelevant: Bool = false
    ) {
        self.id = id
        self.timestamp = timestamp
        self.type = type
        self.title = title
        self.details = details
        self.isSecurityRelevant = isSecurityRelevant
    }

    public var formattedDate: String {
        let date = Date(timeIntervalSince1970: TimeInterval(timestamp) / 1000.0)
        let formatter = DateFormatter()
        formatter.dateStyle = .short
        formatter.timeStyle = .medium
        return formatter.string(from: date)
    }
}
