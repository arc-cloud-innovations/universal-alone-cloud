import Foundation

public struct LogRedaction: Sendable {
    public static func redact(_ message: String) -> String {
        SensitiveDataRedactor.sanitizeLogString(message)
    }
}
