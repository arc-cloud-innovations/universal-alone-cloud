import SwiftUI

public struct ConnectedDevicesView: View {
    @StateObject private var viewModel = ConnectedDevicesViewModel()
    @Binding public var selectedTab: String
    @State private var showingDisconnectModal = false
    @State private var showingRevokeModal = false

    public init(selectedTab: Binding<String>) {
        self._selectedTab = selectedTab
    }

    public var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Connected Devices")
                            .font(.title2)
                            .fontWeight(.bold)
                        Text("Android ALONE Brain devices authorized to control this Mac")
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                    }
                    Spacer()
                    Button("Pair New Device") {
                        selectedTab = "pairing"
                    }
                    .buttonStyle(.borderedProminent)
                }

                if viewModel.devices.isEmpty {
                    EmptyStateView(
                        title: "No devices paired yet.",
                        subtitle: "Pair your Android ALONE Brain to manage notifications, check system status, and automate actions.",
                        systemImage: "laptopcomputer.and.iphone",
                        actionTitle: "Display Mac QR Code",
                        action: { selectedTab = "pairing" }
                    )
                    .frame(maxWidth: .infinity)
                } else {
                    if let sel = viewModel.selectedDevice {
                        DeviceDetailsView(
                            device: sel,
                            isCurrentlyConnected: (sel.fingerprint == viewModel.activeBrainFingerprint),
                            onDisconnect: { showingDisconnectModal = true },
                            onRevoke: { showingRevokeModal = true }
                        )
                    } else {
                        DeviceListView(
                            devices: viewModel.devices,
                            connectedDeviceId: viewModel.activeBrainFingerprint,
                            onSelect: { dev in
                                viewModel.selectedDevice = dev
                            }
                        )
                    }
                }
            }
            .padding(24)
        }
        .sheet(isPresented: $showingDisconnectModal) {
            if let dev = viewModel.selectedDevice {
                DisconnectConfirmationView(
                    deviceName: dev.name,
                    onConfirm: {
                        viewModel.disconnect(device: dev)
                        showingDisconnectModal = false
                    },
                    onCancel: { showingDisconnectModal = false }
                )
            }
        }
        .sheet(isPresented: $showingRevokeModal) {
            if let dev = viewModel.selectedDevice {
                RevokeDeviceConfirmationView(
                    deviceName: dev.name,
                    onConfirm: {
                        viewModel.revoke(device: dev)
                        showingRevokeModal = false
                    },
                    onCancel: { showingRevokeModal = false }
                )
            }
        }
    }
}
