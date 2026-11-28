import Foundation

public struct NexusMessage: Codable, Sendable {
    public let messageId: String
    public let type: String
    public let timestamp: Int64
    public let payload: [String: String]?

    public init(
        messageId: String = UUID().uuidString,
        type: String,
        timestamp: Int64 = DateProvider.currentTimestampMillis(),
        payload: [String: String]? = nil
    ) {
        self.messageId = messageId
        self.type = type
        self.timestamp = timestamp
        self.payload = payload
    }
}
