import SwiftUI

public struct PairingCountdownView: View {
    public let remainingSeconds: Int

    public var body: some View {
        HStack(spacing: 6) {
            Image(systemName: "clock")
                .foregroundColor(remainingSeconds < 30 ? .red : .secondary)
            Text("Expires in: \(formatTime(remainingSeconds))")
                .font(.subheadline)
                .foregroundColor(remainingSeconds < 30 ? .red : .secondary)
                .fontWeight(.medium)
        }
    }

    private func formatTime(_ sec: Int) -> String {
        let m = sec / 60
        let s = sec % 60
        return String(format: "%02d:%02d", m, s)
    }
}
