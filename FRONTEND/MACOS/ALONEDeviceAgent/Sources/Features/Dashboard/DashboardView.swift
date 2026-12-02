import SwiftUI

public struct DashboardView: View {
    @StateObject private var viewModel = DashboardViewModel()
    @Binding public var selectedTab: String

    public init(selectedTab: Binding<String>) {
        self._selectedTab = selectedTab
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("ALONE Device Agent")
                            .font(.largeTitle)
                            .fontWeight(.bold)
                        Text("STONE Nexus 1.0 • Universal Cloud Innovations")
                            .font(.caption)
                            .foregroundColor(.secondary)
                    }
                    Spacer()
                }
                .padding(.bottom, 8)

                DeviceStatusCard(
                    deviceName: viewModel.state.deviceName,
                    deviceId: viewModel.state.deviceId,
                    osVersion: ProcessInfo.processInfo.operatingSystemVersionString,
                    status: viewModel.state.status
                )

                PairingStatusCard(
                    status: viewModel.state.status,
                    activeBrainName: viewModel.state.activeBrainName,
                    onPairClicked: {
                        selectedTab = "pairing"
                    }
                )

                ConnectionSummaryView(
                    trustedDeviceCount: viewModel.state.trustedDeviceCount,
                    onViewDevices: {
                        selectedTab = "devices"
                    }
                )

                RecentActivityView()
            }
            .padding(24)
        }
    }
}
