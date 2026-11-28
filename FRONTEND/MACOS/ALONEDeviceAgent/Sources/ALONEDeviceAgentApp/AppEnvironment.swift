import Foundation

public struct AppEnvironment: Sendable {
    public static let current = AppEnvironment()
    public let appName = "ALONE Device Agent"
    public let companyName = "UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED"
    public let appVersion = "1.0.0"
    public let nexusProtocolVersion = "1.0.0"
    public let isDebug = false
}
