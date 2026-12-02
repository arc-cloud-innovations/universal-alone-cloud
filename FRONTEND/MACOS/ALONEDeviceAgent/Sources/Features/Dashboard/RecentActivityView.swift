import SwiftUI

public struct RecentActivityView: View {
    @State private var recentEvents: [ActivityEvent] = []

    public var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Recent Security & Connection Events")
                .font(.headline)

            if recentEvents.isEmpty {
                Text("No recent security events.")
                    .font(.caption)
                    .foregroundColor(.secondary)
                    .padding(.vertical, 8)
            } else {
                VStack(spacing: 6) {
                    ForEach(recentEvents.prefix(3)) { ev in
                        HStack {
                            Circle()
                                .fill(ev.isSecurityRelevant ? Color.orange : Color.blue)
                                .frame(width: 6, height: 6)
                            Text(ev.title)
                                .font(.caption)
                                .fontWeight(.medium)
                            Spacer()
                            Text(ev.formattedDate)
                                .font(.caption2)
                                .foregroundColor(.secondary)
                        }
                    }
                }
            }
        }
        .aloneCardStyle()
        .onAppear {
            recentEvents = AppLogger.shared.getRecentEvents(limit: 3)
        }
    }
}
