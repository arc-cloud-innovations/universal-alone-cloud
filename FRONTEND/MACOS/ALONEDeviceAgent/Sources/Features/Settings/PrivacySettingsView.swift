import SwiftUI

public struct PrivacySettingsView: View {
    public var body: some View {
        Form {
            Section("Data & Privacy") {
                Text(PrivacyPolicy.summary)
                    .font(.caption)
                    .foregroundColor(.secondary)
                Text(PrivacyPolicy.dataRetention)
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
        }
        .formStyle(.grouped)
    }
}
