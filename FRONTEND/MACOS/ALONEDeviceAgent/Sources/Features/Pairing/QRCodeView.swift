import SwiftUI

public struct QRCodeView: View {
    public let payloadString: String

    public var body: some View {
        VStack(spacing: 12) {
            if let image = QRCodeGenerator.generateImage(from: payloadString, size: 220) {
                Image(nsImage: image)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 220, height: 220)
                    .padding(12)
                    .background(Color.white)
                    .cornerRadius(12)
                    .shadow(color: Color.black.opacity(0.1), radius: 4, x: 0, y: 2)
            } else {
                RoundedRectangle(cornerRadius: 12)
                    .fill(Color.gray.opacity(0.2))
                    .frame(width: 220, height: 220)
                    .overlay(
                        Text("Generating QR Code...")
                            .font(.caption)
                            .foregroundColor(.secondary)
                    )
            }
        }
    }
}
