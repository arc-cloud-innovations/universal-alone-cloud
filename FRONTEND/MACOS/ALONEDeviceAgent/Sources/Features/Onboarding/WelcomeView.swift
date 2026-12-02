import SwiftUI

public struct WelcomeView: View {
    public let onGetStarted: () -> Void

    public var body: some View {
        VStack(spacing: 20) {
            Image(systemName: "laptopcomputer.and.iphone")
                .font(.system(size: 64))
                .foregroundColor(.blue)

            Text("Welcome to ALONE Device Agent")
                .font(.largeTitle)
                .fontWeight(.bold)

            Text("Connect your Mac to your Android ALONE Brain securely with zero-trust STONE Nexus 1.0 architecture.")
                .font(.body)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 420)

            Button("Get Started", action: onGetStarted)
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .padding(.top, 16)
        }
        .padding(40)
    }
}
