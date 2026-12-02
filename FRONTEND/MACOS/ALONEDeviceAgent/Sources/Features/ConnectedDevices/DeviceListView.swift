import SwiftUI

public struct DeviceListView: View {
    public let devices: [TrustedDevice]
    public let connectedDeviceId: String?
    public let onSelect: (TrustedDevice) -> Void

    public var body: some View {
        VStack(spacing: 8) {
            ForEach(devices) { dev in
                DeviceRowView(
                    device: dev,
                    isCurrentlyConnected: (dev.fingerprint == connectedDeviceId),
                    onSelect: { onSelect(dev) }
                )
            }
        }
    }
}
