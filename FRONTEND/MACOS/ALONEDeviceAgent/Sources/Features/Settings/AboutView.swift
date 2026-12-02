import SwiftUI

public struct AboutView: View {
    public var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "shield.lefthalf.filled.badge.checkmark")
                .font(.system(size: 48))
                .foregroundColor(.blue)

            Text("ALONE Device Agent")
                .font(.title)
                .fontWeight(.bold)

            Text("Version 1.0.0 (Build 1)")
                .font(.caption)
                .foregroundColor(.secondary)

            Text("STONE Nexus 1.0 Secure Device Connection System")
                .font(.subheadline)
                .foregroundColor(.secondary)

            Divider()
                .frame(maxWidth: 300)

            Text("UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED")
                .font(.caption)
                .fontWeight(.semibold)

            Text("All Rights Reserved.")
                .font(.caption2)
                .foregroundColor(.secondary)
        }
        .padding(32)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}
