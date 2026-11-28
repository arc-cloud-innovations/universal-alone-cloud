import Foundation

public struct MacActionResult: Codable, Sendable {
    public let operationId: String
    public let success: Bool
    public let result: [String: String]?
    public let error: String?

    public init(operationId: String, success: Bool, result: [String: String]?, error: String?) {
        self.operationId = operationId
        self.success = success
        self.result = result
        self.error = error
    }
}
