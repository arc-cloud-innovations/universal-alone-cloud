import SwiftUI

public struct DeviceStatusCard: View {
    public let deviceName: String
    public let deviceId: String
    public let osVersion: String
    public let status: ConnectionStatus

    public var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Image(systemName: "laptopcomputer")
                    .font(.title2)
                    .foregroundColor(.blue)
                VStack(alignment: .leading, spacing: 2) {
                    Text(deviceName)
                        .font(.headline)
                    Text("Device ID: \(deviceId)")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                Spacer()
                StatusBadge(status: status)
            }
            Divider()
            HStack {
                Text("Operating System:")
                    .font(.caption)
                    .foregroundColor(.secondary)
                Text(osVersion)
                    .font(.caption)
                    .fontWeight(.medium)
            }
        }
        .aloneCardStyle()
    }
}

public struct StatusBadge: View {
    public let status: ConnectionStatus

    public var body: some View {
        Text(status.displayName)
            .font(.caption2)
            .fontWeight(.semibold)
            .padding(.horizontal, 8)
            .padding(.vertical, 4)
            .background(badgeColor.opacity(0.15))
            .foregroundColor(badgeColor)
            .cornerRadius(6)
    }

    private var badgeColor: Color {
        switch status {
        case .connected: return .green
        case .waitingForPairing, .pairingRequested, .connecting: return .blue
        case .revoked: return .red
        default: return .gray
        }
    }
}
