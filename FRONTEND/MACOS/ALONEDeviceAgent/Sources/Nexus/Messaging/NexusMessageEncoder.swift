import Foundation

public struct NexusMessageEncoder: Sendable {
    public static func encode<T: Encodable>(_ value: T) -> Data? {
        let encoder = JSONEncoder()
        return try? encoder.encode(value)
    }

    public static func encodeToString<T: Encodable>(_ value: T) -> String {
        guard let data = encode(value) else { return "" }
        return String(data: data, encoding: .utf8) ?? ""
    }
}
