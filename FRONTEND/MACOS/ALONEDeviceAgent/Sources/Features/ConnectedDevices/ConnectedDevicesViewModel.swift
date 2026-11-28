import Foundation
import Combine

public final class ConnectedDevicesViewModel: ObservableObject {
    @Published public var devices: [TrustedDevice] = []
    @Published public var selectedDevice: TrustedDevice?
    @Published public var activeBrainFingerprint: String?

    private var cancellables = Set<AnyCancellable>()

    public init() {
        let reg = TrustedDeviceRegistry.shared
        reg.$devices
            .receive(on: DispatchQueue.main)
            .assign(to: \.devices, on: self)
            .store(in: &cancellables)

        ConnectionStateStore.shared.$connectedBrainFingerprint
            .receive(on: DispatchQueue.main)
            .assign(to: \.activeBrainFingerprint, on: self)
            .store(in: &cancellables)
    }

    public func disconnect(device: TrustedDevice) {
        NexusTransport.shared.disconnect()
    }

    public func revoke(device: TrustedDevice) {
        _ = TrustedDeviceRegistry.shared.revokeDevice(id: device.deviceId)
        if selectedDevice?.id == device.id {
            selectedDevice = nil
        }
    }
}
