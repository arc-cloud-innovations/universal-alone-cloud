import Foundation

public struct OperationRequest: Codable, Sendable {
    public let operationId: String
    public let capability: String
    public let parameters: [String: String]?
}

public struct OperationResponse: Codable, Sendable {
    public let operationId: String
    public let success: Bool
    public let result: [String: String]?
    public let error: String?
}
