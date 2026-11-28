import SwiftUI

public struct ConnectionSettingsView: View {
    @State private var port = String(NexusTransport.shared.listeningPort)
    @State private var ipList = LocalNetworkDiscovery.shared.getLocalIPAddresses().joined(separator: ", ")

    public var body: some View {
        Form {
            Section("Network Transport") {
                LabeledContent("Transport Protocol", value: "TCP / TLS (STONE Nexus 1.0)")
                LabeledContent("Listening Port", value: port)
                LabeledContent("Local Network IP(s)", value: ipList)
            }
        }
        .formStyle(.grouped)
    }
}
