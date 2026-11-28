import SwiftUI

public struct PairingInstructionsView: View {
    public var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("How to pair with Android ALONE Brain:")
                .font(.headline)
            VStack(alignment: .leading, spacing: 6) {
                InstructionRow(step: "1", text: "Open the ALONE application on your Android phone.")
                InstructionRow(step: "2", text: "Tap on 'Pair New Device' or 'Scan QR'.")
                InstructionRow(step: "3", text: "Scan the QR code displayed above.")
                InstructionRow(step: "4", text: "Review requested capabilities and tap Approve.")
            }
        }
        .padding()
        .background(Color.aloneCardBackground)
        .cornerRadius(10)
    }
}

public struct InstructionRow: View {
    public let step: String
    public let text: String

    public var body: some View {
        HStack(alignment: .top, spacing: 8) {
            Text(step)
                .font(.caption)
                .fontWeight(.bold)
                .frame(width: 18, height: 18)
                .background(Color.blue.opacity(0.2))
                .foregroundColor(.blue)
                .clipShape(Circle())
            Text(text)
                .font(.caption)
                .foregroundColor(.secondary)
        }
    }
}
