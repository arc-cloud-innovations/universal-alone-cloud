import SwiftUI

public struct DeviceRowView: View {
    public let device: TrustedDevice
    public let isCurrentlyConnected: Bool
    public let onSelect: () -> Void

    public var body: some View {
        Button(action: onSelect) {
            HStack(spacing: 12) {
                Image(systemName: "phone.fill")
                    .font(.title3)
                    .foregroundColor(.blue)
                VStack(alignment: .leading, spacing: 2) {
                    Text(device.name)
                        .font(.headline)
                    Text("Fingerprint: \(device.fingerprint)")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                Spacer()
                if isCurrentlyConnected {
                    StatusBadge(status: .connected)
                } else if device.isRevoked {
                    StatusBadge(status: .revoked)
                } else {
                    StatusBadge(status: .disconnected)
                }
                Image(systemName: "chevron.right")
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            .padding(12)
        }
        .buttonStyle(.plain)
        .background(Color.aloneCardBackground)
        .cornerRadius(8)
    }
}
