import SwiftUI

public struct PairingErrorView: View {
    public let error: String
    public let onRetry: () -> Void

    public var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "xmark.circle.fill")
                .font(.largeTitle)
                .foregroundColor(.red)
            Text("Pairing Failed")
                .font(.headline)
            Text(error)
                .font(.subheadline)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
            Button("Regenerate QR Code", action: onRetry)
                .buttonStyle(.borderedProminent)
        }
        .padding()
    }
}
