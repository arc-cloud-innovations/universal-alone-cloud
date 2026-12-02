import Foundation

public protocol ActivityLogging: AnyObject, Sendable {
    func log(type: String, title: String, details: String, isSecurityRelevant: Bool)
    func getRecentEvents(limit: Int) -> [ActivityEvent]
    func clearLogs()
}
