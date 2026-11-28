import SwiftUI

public struct DisconnectConfirmationView: View {
    public let deviceName: String
    public let onConfirm: () -> Void
    public let onCancel: () -> Void

    public var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "wifi.slash")
                .font(.system(size: 36))
                .foregroundColor(.orange)
            Text("Disconnect Session?")
                .font(.headline)
            Text("Disconnecting will pause active communication with \(deviceName). Pairing credentials remain intact until revoked.")
                .font(.caption)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
            HStack(spacing: 12) {
                Button("Cancel", action: onCancel)
                    .buttonStyle(.bordered)
                Button("Disconnect", action: onConfirm)
                    .buttonStyle(.borderedProminent)
                    .tint(.orange)
            }
        }
        .padding(20)
    }
}
