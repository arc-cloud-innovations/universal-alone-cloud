import Foundation

public final class AppLifecycle: @unchecked Sendable {
    public static let shared = AppLifecycle()
    private var isStarted = false

    private init() {}

    public func onLaunch() {
        guard !isStarted else { return }
        isStarted = true
        print("[ALONE AppLifecycle] Starting ALONE Device Agent...")
        print("[ALONE AppLifecycle] Initializing AppDependencies...")
        _ = AppDependencies.shared
        print("[ALONE AppLifecycle] Starting NexusLifecycleManager services...")
        NexusLifecycleManager.shared.startServices()
        print("[ALONE AppLifecycle] Logging launch...")
        AppLogger.shared.log(
            type: "LIFECYCLE",
            title: "Agent Started",
            details: "ALONE Device Agent started with device ID \(DeviceIdentityManager.shared.deviceId)",
            isSecurityRelevant: false
        )
        print("[ALONE AppLifecycle] Agent launch sequence complete!")
    }

    public func onTerminate() {
        print("[ALONE AppLifecycle] Terminating ALONE Device Agent...")
        NexusLifecycleManager.shared.stopServices()
    }
}
