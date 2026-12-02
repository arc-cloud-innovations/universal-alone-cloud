import Foundation

public struct ActivityLogPersistence: Sendable {
    private static let key = "alone_activity_logs_json"

    public static func load() -> [ActivityEvent] {
        guard let json = UserDefaults.standard.string(forKey: key),
              let data = json.data(using: .utf8),
              let list = try? JSONDecoder().decode([ActivityEvent].self, from: data) else {
            return []
        }
        return list
    }

    public static func save(_ events: [ActivityEvent]) {
        guard let data = try? JSONEncoder().encode(events),
              let json = String(data: data, encoding: .utf8) else { return }
        UserDefaults.standard.set(json, forKey: key)
    }
}
