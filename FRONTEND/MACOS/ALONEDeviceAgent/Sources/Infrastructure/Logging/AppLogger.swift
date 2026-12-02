import Foundation

public final class AppLogger: ActivityLogging, @unchecked Sendable {
    public static let shared = AppLogger()

    private var events: [ActivityEvent] = []
    private let lock = NSLock()
    private let maxEvents = 500

    private init() {
        self.events = ActivityLogPersistence.load()
    }

    public func log(type: String, title: String, details: String, isSecurityRelevant: Bool = false) {
        lock.lock()
        defer { lock.unlock() }

        let cleanDetails = LogRedaction.redact(details)
        let event = ActivityEvent(
            type: type,
            title: title,
            details: cleanDetails,
            isSecurityRelevant: isSecurityRelevant
        )

        events.insert(event, at: 0)
        if events.count > maxEvents {
            events = Array(events.prefix(maxEvents))
        }

        ActivityLogPersistence.save(events)
        print("[ALONE Log] [\(type)] \(title): \(cleanDetails)")
    }

    public func getRecentEvents(limit: Int = 50) -> [ActivityEvent] {
        lock.lock()
        defer { lock.unlock() }
        return Array(events.prefix(limit))
    }

    public func clearLogs() {
        lock.lock()
        defer { lock.unlock() }
        events.removeAll()
        ActivityLogPersistence.save([])
    }
}
