import SwiftUI

public struct RevokeDeviceConfirmationView: View {
    public let deviceName: String
    public let onConfirm: () -> Void
    public let onCancel: () -> Void

    public var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "trash.circle.fill")
                .font(.system(size: 36))
                .foregroundColor(.red)
            Text("Revoke Device Authorization?")
                .font(.headline)
            Text("Revoking will permanently delete all session tokens and keys for \(deviceName). You must re-scan the Mac QR code to reconnect.")
                .font(.caption)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
            HStack(spacing: 12) {
                Button("Cancel", action: onCancel)
                    .buttonStyle(.bordered)
                Button("Revoke Authorization", action: onConfirm)
                    .buttonStyle(.borderedProminent)
                    .tint(.red)
            }
        }
        .padding(20)
    }
}
