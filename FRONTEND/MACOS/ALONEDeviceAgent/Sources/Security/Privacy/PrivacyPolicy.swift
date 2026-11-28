import Foundation

public struct PrivacyPolicy: Sendable {
    public static let summary = "ALONE Device Agent operates strictly locally. No private keys, credentials, or personal telemetry are uploaded to external servers. Pairing only occurs with the explicitly approved Android ALONE Brain."
    public static let dataRetention = "Pairing sessions expire after 300 seconds. Audit logs are kept locally in memory and rotated after 500 events."
}
