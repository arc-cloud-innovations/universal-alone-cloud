import Foundation

public final class ActivityLogViewModel: ObservableObject {
    @Published public var events: [ActivityEvent] = []

    public func loadEvents() {
        self.events = AppLogger.shared.getRecentEvents(limit: 100)
    }

    public func clearAll() {
        AppLogger.shared.clearLogs()
        self.events = []
    }
}
