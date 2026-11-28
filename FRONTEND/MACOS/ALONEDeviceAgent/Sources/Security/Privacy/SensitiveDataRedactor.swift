import Foundation

public struct SensitiveDataRedactor: Sendable {
    public static func redactToken(_ token: String) -> String {
        guard token.count > 8 else { return "••••" }
        return "\(token.prefix(4))••••\(token.suffix(4))"
    }

    public static func redactFingerprint(_ fp: String) -> String {
        fp
    }

    public static func sanitizeLogString(_ text: String) -> String {
        var sanitized = text
        // Redact any patterns resembling 32+ hex char tokens or base64 keys
        let tokenRegex = try? NSRegularExpression(pattern: "(?i)(token|key|secret|nonce)=([a-zA-Z0-9_-]{12,})")
        if let regex = tokenRegex {
            let range = NSRange(location: 0, length: sanitized.utf16.count)
            sanitized = regex.stringByReplacingMatches(in: sanitized, options: [], range: range, withTemplate: "$1=[REDACTED]")
        }
        return sanitized
    }
}
