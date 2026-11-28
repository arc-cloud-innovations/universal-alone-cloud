import SwiftUI

public struct PairingView: View {
    @StateObject private var viewModel = PairingViewModel()

    public init() {}

    public var body: some View {
        ScrollView {
            VStack(spacing: 20) {
                VStack(spacing: 4) {
                    Text("Pair Mac with Android ALONE Brain")
                        .font(.title2)
                        .fontWeight(.bold)
                    Text("Scan this QR code from your Android ALONE application")
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                }

                if viewModel.isConnected {
                    VStack(spacing: 12) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 48))
                            .foregroundColor(.green)
                        Text("Connected & Authorized")
                            .font(.headline)
                        if let b = viewModel.connectedBrainName {
                            Text("Paired with: \(b)")
                                .font(.subheadline)
                                .foregroundColor(.secondary)
                        }
                    }
                    .padding(32)
                    .aloneCardStyle()
                } else if viewModel.pairingStatus == .expired {
                    PairingErrorView(error: "The pairing session has expired for security.", onRetry: {
                        viewModel.startPairing()
                    })
                } else {
                    VStack(spacing: 16) {
                        QRCodeView(payloadString: viewModel.payloadString)

                        PairingCountdownView(remainingSeconds: viewModel.remainingSeconds)

                        PairingStatusView(status: viewModel.pairingStatus)

                        HStack(spacing: 12) {
                            Button("Refresh QR Code") {
                                viewModel.startPairing()
                            }
                            .buttonStyle(.bordered)

                            Button("Cancel") {
                                viewModel.stopPairing()
                            }
                            .buttonStyle(.plain)
                            .foregroundColor(.secondary)
                        }
                    }
                    .padding()
                    .aloneCardStyle()

                    PairingInstructionsView()
                }
            }
            .padding(24)
        }
        .onAppear {
            if !viewModel.isConnected && viewModel.payloadString.isEmpty {
                viewModel.startPairing()
            }
        }
    }
}
