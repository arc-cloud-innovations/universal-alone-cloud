import SwiftUI

public struct PairingStatusView: View {
    public let status: PairingStatus

    public var body: some View {
        HStack(spacing: 8) {
            Circle()
                .fill(colorForStatus)
                .frame(width: 8, height: 8)
            Text(status.description)
                .font(.caption)
                .fontWeight(.medium)
        }
    }

    private var colorForStatus: Color {
        switch status {
        case .approved: return .green
        case .displayingQR, .scanned, .pendingApproval: return .blue
        case .rejected, .expired: return .red
        case .idle: return .gray
        }
    }
}
