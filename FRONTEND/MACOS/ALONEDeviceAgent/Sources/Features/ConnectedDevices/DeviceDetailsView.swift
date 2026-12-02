import SwiftUI

public struct DeviceDetailsView: View {
    public let device: TrustedDevice
    public let isCurrentlyConnected: Bool
    public let onDisconnect: () -> Void
    public let onRevoke: () -> Void

    public var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(device.name)
                        .font(.title3)
                        .fontWeight(.bold)
                    Text("Platform: \(device.platform) • Registered")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                Spacer()
                if isCurrentlyConnected {
                    StatusBadge(status: .connected)
                } else if device.isRevoked {
                    StatusBadge(status: .revoked)
                }
            }

            Divider()

            VStack(alignment: .leading, spacing: 6) {
                Text("Device Fingerprint:")
                    .font(.caption)
                    .foregroundColor(.secondary)
                Text(device.fingerprint)
                    .font(.system(.caption, design: .monospaced))
            }

            VStack(alignment: .leading, spacing: 6) {
                Text("Pairing Date:")
                    .font(.caption)
                    .foregroundColor(.secondary)
                Text(DateProvider.formatted(timestamp: device.pairedAt))
                    .font(.caption)
            }

            DevicePermissionsView(grantedScopes: device.grantedScopes)

            HStack(spacing: 12) {
                if isCurrentlyConnected {
                    Button("Disconnect Session", action: onDisconnect)
                        .buttonStyle(.bordered)
                }

                Button("Revoke Authorization", action: onRevoke)
                    .buttonStyle(.borderedProminent)
                    .tint(.red)
            }
            .padding(.top, 8)
        }
        .padding(16)
        .aloneCardStyle()
    }
}
