import SwiftUI

public struct ActivityRowView: View {
    public let event: ActivityEvent

    public var body: some View {
        HStack(alignment: .top, spacing: 12) {
            Image(systemName: event.isSecurityRelevant ? "shield.lefthalf.filled" : "clock")
                .foregroundColor(event.isSecurityRelevant ? .orange : .blue)
                .padding(.top, 2)

            VStack(alignment: .leading, spacing: 3) {
                HStack {
                    Text(event.title)
                        .font(.subheadline)
                        .fontWeight(.semibold)
                    Spacer()
                    Text(event.formattedDate)
                        .font(.caption2)
                        .foregroundColor(.secondary)
                }

                Text(event.details)
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
        }
        .padding(10)
        .background(Color.aloneCardBackground)
        .cornerRadius(8)
    }
}
