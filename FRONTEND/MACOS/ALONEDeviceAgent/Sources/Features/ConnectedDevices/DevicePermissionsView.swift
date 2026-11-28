import SwiftUI

public struct DevicePermissionsView: View {
    public let grantedScopes: [String]

    public var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Granted Capability Scopes:")
                .font(.caption)
                .fontWeight(.bold)
                .foregroundColor(.secondary)

            if grantedScopes.isEmpty {
                Text("No capability scopes granted yet.")
                    .font(.caption)
                    .foregroundColor(.secondary)
            } else {
                ForEach(grantedScopes, id: \.self) { scope in
                    HStack(spacing: 6) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.caption)
                            .foregroundColor(.green)
                        Text(scope)
                            .font(.caption)
                        Spacer()
                        Text(PermissionPolicy.description(for: scope))
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }
                }
            }
        }
        .padding(12)
        .background(Color.gray.opacity(0.06))
        .cornerRadius(8)
    }
}
