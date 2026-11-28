import Foundation
import Combine

public final class DashboardViewModel: ObservableObject {
    @Published public var state: DashboardState
    private var cancellables = Set<AnyCancellable>()

    public init() {
        let identity = DeviceIdentityManager.shared
        let connStore = ConnectionStateStore.shared
        let registry = TrustedDeviceRegistry.shared

        self.state = DashboardState(
            deviceName: identity.deviceName,
            deviceId: identity.deviceId,
            status: connStore.status,
            trustedDeviceCount: registry.getAllDevices().count,
            activeBrainName: connStore.connectedBrainName
        )

        connStore.$status
            .receive(on: DispatchQueue.main)
            .sink { [weak self] status in
                self?.state.status = status
                self?.state.activeBrainName = ConnectionStateStore.shared.connectedBrainName
            }
            .store(in: &cancellables)

        registry.$devices
            .receive(on: DispatchQueue.main)
            .sink { [weak self] devs in
                self?.state.trustedDeviceCount = devs.count
            }
            .store(in: &cancellables)
    }
}
