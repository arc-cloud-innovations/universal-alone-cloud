import SwiftUI

public struct SetupView: View {
    public let onComplete: () -> Void

    public var body: some View {
        VStack(spacing: 16) {
            Text("Ready to Pair")
                .font(.title)
                .fontWeight(.bold)
            Text("The Mac agent is running in the background. Display the QR code whenever you are ready to connect your Android phone.")
                .font(.subheadline)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 380)

            Button("Go to Dashboard", action: onComplete)
                .buttonStyle(.borderedProminent)
        }
        .padding(32)
    }
}
