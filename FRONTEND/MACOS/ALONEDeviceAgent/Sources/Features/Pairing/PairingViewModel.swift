import Foundation
import Combine

public final class PairingViewModel: ObservableObject {
    @Published public var payloadString: String = ""
    @Published public var remainingSeconds: Int = 300
    @Published public var pairingStatus: PairingStatus = .idle
    @Published public var isConnected: Bool = false
    @Published public var connectedBrainName: String?

    private var cancellables = Set<AnyCancellable>()

    public init() {
        let coord = PairingCoordinator.shared
        coord.$currentPayloadString
            .receive(on: DispatchQueue.main)
            .assign(to: \.payloadString, on: self)
            .store(in: &cancellables)

        coord.$remainingSeconds
            .receive(on: DispatchQueue.main)
            .assign(to: \.remainingSeconds, on: self)
            .store(in: &cancellables)

        coord.$pairingStatus
            .receive(on: DispatchQueue.main)
            .assign(to: \.pairingStatus, on: self)
            .store(in: &cancellables)

        ConnectionStateStore.shared.$status
            .receive(on: DispatchQueue.main)
            .sink { [weak self] stat in
                self?.isConnected = stat.isConnected
                self?.connectedBrainName = ConnectionStateStore.shared.connectedBrainName
            }
            .store(in: &cancellables)
    }

    public func startPairing() {
        let endpoints = LocalNetworkDiscovery.shared.getEndpoints(port: NexusTransport.shared.listeningPort)
        PairingCoordinator.shared.startNewPairingSession(endpoints: endpoints)
    }

    public func stopPairing() {
        PairingCoordinator.shared.stop()
    }
}
