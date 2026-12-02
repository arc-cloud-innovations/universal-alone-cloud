import SwiftUI

public struct ALONEButton: View {
    public let title: String
    public let systemImage: String?
    public let isDestructive: Bool
    public let action: () -> Void

    public init(title: String, systemImage: String? = nil, isDestructive: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.systemImage = systemImage
        self.isDestructive = isDestructive
        self.action = action
    }

    public var body: some View {
        Button(role: isDestructive ? .destructive : nil, action: action) {
            HStack(spacing: 6) {
                if let img = systemImage {
                    Image(systemName: img)
                }
                Text(title)
            }
            .fontWeight(.medium)
        }
        .buttonStyle(.borderedProminent)
        .tint(isDestructive ? .red : .blue)
    }
}
