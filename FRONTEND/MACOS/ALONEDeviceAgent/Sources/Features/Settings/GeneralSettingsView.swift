import SwiftUI

public struct GeneralSettingsView: View {
    @State private var launchAtLogin = false
    @State private var showInMenuBar = true

    public var body: some View {
        Form {
            Section("Preferences") {
                Toggle("Show in Menu Bar", isOn: $showInMenuBar)
                Toggle("Launch at Login", isOn: $launchAtLogin)
            }
            Section("Device Information") {
                LabeledContent("Device Name", value: Host.current().localizedName ?? "Mac")
                LabeledContent("Operating System", value: ProcessInfo.processInfo.operatingSystemVersionString)
            }
        }
        .formStyle(.grouped)
    }
}
