import SwiftUI

public struct ActivityLogView: View {
    @StateObject private var viewModel = ActivityLogViewModel()

    public init() {}

    public var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Activity & Security Log")
                        .font(.title2)
                        .fontWeight(.bold)
                    Text("Audit trail of pairing sessions, authenticated connections, and actions")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
                Spacer()
                Button("Clear Logs") {
                    viewModel.clearAll()
                }
                .buttonStyle(.bordered)
            }
            .padding(.horizontal, 24)
            .padding(.top, 24)

            if viewModel.events.isEmpty {
                EmptyStateView(
                    title: "No activity recorded yet.",
                    subtitle: "Security and pairing audit events will appear here.",
                    systemImage: "list.clipboard"
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView {
                    LazyVStack(spacing: 8) {
                        ForEach(viewModel.events) { ev in
                            ActivityRowView(event: ev)
                        }
                    }
                    .padding(.horizontal, 24)
                    .padding(.bottom, 24)
                }
            }
        }
        .onAppear {
            viewModel.loadEvents()
        }
    }
}
