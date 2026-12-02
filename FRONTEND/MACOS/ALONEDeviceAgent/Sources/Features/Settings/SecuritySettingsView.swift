import SwiftUI

public struct SecuritySettingsView: View {
    @State private var deviceId = DeviceIdentityManager.shared.deviceId
    @State private var fingerprint = DeviceIdentityManager.shared.fingerprint

    public var body: some View {
        Form {
            Section("Device Identity") {
                LabeledContent("Device Identifier", value: deviceId)
                LabeledContent("Public Fingerprint", value: fingerprint)
                LabeledContent("Key Storage", value: "Apple Keychain (Hardware-backed)")
            }
            Section("Pairing & Zero-Trust") {
                LabeledContent("Pairing Nonce Life", value: "300 Seconds")
                LabeledContent("Capability Policy", value: "Strict Default-Deny")
                LabeledContent("Replay Protection", value: "Active (Single-use nonces)")
            }
        }
        .formStyle(.grouped)
    }
}
