import SwiftUI

public struct PairingStatusCard: View {
    public let status: ConnectionStatus
    public let activeBrainName: String?
    public let onPairClicked: () -> Void

    public var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Image(systemName: "qrcode.viewfinder")
                    .font(.title2)
                    .foregroundColor(.blue)
                VStack(alignment: .leading, spacing: 2) {
                    Text("STONE Nexus Pairing")
                        .font(.headline)
                    Text(status.isConnected ? "Authorized with Android ALONE Brain" : "Pair with Android ALONE Brain")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                Spacer()
                if !status.isConnected {
                    Button("Pair Device", action: onPairClicked)
                        .buttonStyle(.borderedProminent)
                }
            }

            if let brain = activeBrainName, status.isConnected {
                HStack(spacing: 8) {
                    Image(systemName: "checkmark.shield.fill")
                        .foregroundColor(.green)
                    Text("Paired to: \(brain)")
                        .font(.subheadline)
                        .fontWeight(.medium)
                }
                .padding(.top, 4)
            }
        }
        .aloneCardStyle()
    }
}
