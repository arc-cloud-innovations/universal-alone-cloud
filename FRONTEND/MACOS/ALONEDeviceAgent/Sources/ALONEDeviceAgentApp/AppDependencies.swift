import Foundation

public final class AppDependencies: @unchecked Sendable {
    public static let shared = AppDependencies()

    public let identityManager: DeviceIdentityManager
    public let pairingCoordinator: PairingCoordinator
    public let sessionManager: SessionManager
    public let deviceRegistry: TrustedDeviceRegistry
    public let transport: NexusTransport
    public let authorizationManager: AuthorizationManager
    public let logger: AppLogger

    private init() {
        print("[AppDependencies] Initializing DeviceIdentityManager...")
        self.identityManager = DeviceIdentityManager.shared
        print("[AppDependencies] Initializing PairingCoordinator...")
        self.pairingCoordinator = PairingCoordinator.shared
        print("[AppDependencies] Initializing SessionManager...")
        self.sessionManager = SessionManager.shared
        print("[AppDependencies] Initializing TrustedDeviceRegistry...")
        self.deviceRegistry = TrustedDeviceRegistry.shared
        print("[AppDependencies] Initializing NexusTransport...")
        self.transport = NexusTransport.shared
        print("[AppDependencies] Initializing AuthorizationManager...")
        self.authorizationManager = AuthorizationManager.shared
        print("[AppDependencies] Initializing AppLogger...")
        self.logger = AppLogger.shared
        print("[AppDependencies] All dependencies initialized.")
    }
}
