import SwiftUI

@main
struct ALONEDeviceAgentApp: App {
    @NSApplicationDelegateAdaptor(AppDelegate.self) var appDelegate
    @State private var selectedTab: String = "dashboard"

    init() {
        AppLifecycle.shared.onLaunch()
    }

    var body: some Scene {
        WindowGroup {
            NavigationSplitView {
                List(selection: $selectedTab) {
                    Section("Nexus") {
                        NavigationLink(value: "dashboard") {
                            Label("Dashboard", systemImage: "macwindow")
                        }
                        NavigationLink(value: "pairing") {
                            Label("QR Code / Pair", systemImage: "qrcode.viewfinder")
                        }
                        NavigationLink(value: "devices") {
                            Label("Connected Devices", systemImage: "laptopcomputer.and.iphone")
                        }
                    }

                    Section("Management") {
                        NavigationLink(value: "activity") {
                            Label("Activity Log", systemImage: "list.bullet.rectangle")
                        }
                        NavigationLink(value: "settings") {
                            Label("Settings", systemImage: "gear")
                        }
                    }
                }
                .navigationSplitViewColumnWidth(min: 200, ideal: 220, max: 260)
            } detail: {
                switch selectedTab {
                case "dashboard":
                    DashboardView(selectedTab: $selectedTab)
                case "pairing":
                    PairingView()
                case "devices":
                    ConnectedDevicesView(selectedTab: $selectedTab)
                case "activity":
                    ActivityLogView()
                case "settings":
                    SettingsView()
                default:
                    DashboardView(selectedTab: $selectedTab)
                }
            }
            .frame(minWidth: 800, minHeight: 520)
        }
        .windowStyle(.titleBar)
        .windowToolbarStyle(.unified)
    }
}
