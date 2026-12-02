import Foundation

public struct NexusConfiguration: Sendable {
    public static let defaultPort: UInt16 = 8765
    public static let fallbackPort: UInt16 = 8766
    public static let protocolVersion = "1.0"
}
