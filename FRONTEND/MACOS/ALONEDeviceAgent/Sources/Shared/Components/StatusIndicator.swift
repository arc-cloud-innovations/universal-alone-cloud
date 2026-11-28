import SwiftUI

public struct StatusIndicator: View {
    public let isOnline: Bool
    public let text: String

    public init(isOnline: Bool, text: String) {
        self.isOnline = isOnline
        self.text = text
    }

    public var body: some View {
        HStack(spacing: 6) {
            Circle()
                .fill(isOnline ? Color.aloneSuccess : Color.gray)
                .frame(width: 8, height: 8)
            Text(text)
                .font(.caption)
                .foregroundColor(.secondary)
        }
    }
}
