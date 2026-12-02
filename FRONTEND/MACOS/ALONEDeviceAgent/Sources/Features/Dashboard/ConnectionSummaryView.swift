import SwiftUI

public struct ConnectionSummaryView: View {
    public let trustedDeviceCount: Int
    public let onViewDevices: () -> Void

    public var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text("Trusted Devices")
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                Text("\(trustedDeviceCount)")
                    .font(.title2)
                    .fontWeight(.bold)
            }
            Spacer()
            Button("View Devices", action: onViewDevices)
                .buttonStyle(.bordered)
        }
        .aloneCardStyle()
    }
}
