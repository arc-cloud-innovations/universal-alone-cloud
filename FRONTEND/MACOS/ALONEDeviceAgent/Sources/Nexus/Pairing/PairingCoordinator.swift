import Foundation

public final class PairingCoordinator: ObservableObject, @unchecked Sendable {
    public static let shared = PairingCoordinator()

    @Published public var currentPayloadString: String = ""
    @Published public var activeSession: PairingSession?
    @Published public var remainingSeconds: Int = 300
    @Published public var pairingStatus: PairingStatus = .idle

    private var timer: Timer?

    private init() {}

    public func startNewPairingSession(endpoints: [String]) {
        let session = PairingSessionManager.shared.createPairingSession()
        let identity = DeviceIdentityManager.shared

        let payload = PairingPayload(
            deviceId: identity.deviceId,
            deviceName: identity.deviceName,
            platform: identity.platform,
            sessionId: session.sessionId,
            nonce: session.nonce,
            endpoints: endpoints,
            capabilities: CapabilityCatalog.shared.allCapabilities.map { $0.identifier },
            createdAt: session.createdAt,
            expiresAt: session.expiresAt
        )

        DispatchQueue.main.async {
            self.activeSession = session
            self.currentPayloadString = payload.toJsonString()
            self.pairingStatus = .displayingQR
            self.remainingSeconds = session.remainingSeconds
            self.startCountdown()
        }
    }

    private func startCountdown() {
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            guard let self = self, let session = self.activeSession else { return }
            let rem = session.remainingSeconds
            self.remainingSeconds = rem
            if rem <= 0 {
                self.pairingStatus = .expired
                self.timer?.invalidate()
                self.timer = nil
            }
        }
    }

    public func stop() {
        timer?.invalidate()
        timer = nil
        PairingSessionManager.shared.cancelPairingSession()
        DispatchQueue.main.async {
            self.activeSession = nil
            self.currentPayloadString = ""
            self.pairingStatus = .idle
        }
    }
}
