import SwiftUI

extension View {
    public func aloneCardStyle() -> some View {
        self
            .padding()
            .background(Color.aloneCardBackground)
            .cornerRadius(10)
            .overlay(
                RoundedRectangle(cornerRadius: 10)
                    .stroke(Color.gray.opacity(0.15), lineWidth: 1)
            )
    }
}
