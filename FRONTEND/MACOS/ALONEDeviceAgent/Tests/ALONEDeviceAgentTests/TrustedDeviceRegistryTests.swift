import Foundation

public struct TrustedDeviceRegistryTests {
    public static func run() -> Bool {
        print("  - Running TrustedDeviceRegistryTests...")
        let registry = TrustedDeviceRegistry.shared
        let testDev = TrustedDevice(
            deviceId: "test-android-fp-1",
            name: "Galaxy Phone",
            platform: "Android",
            fingerprint: "SHA256:1234567890abcdef",
            pairedAt: DateProvider.currentTimestampMillis(),
            lastSeenAt: DateProvider.currentTimestampMillis(),
            grantedScopes: ["mac.status"]
        )

        registry.registerDevice(testDev)
        let fetched = registry.getDevice(id: "test-android-fp-1")
        assert(fetched != nil, "Registered device must be retrievable")
        assert(fetched?.name == "Galaxy Phone", "Device name must match")

        let revoked = registry.revokeDevice(id: "test-android-fp-1")
        assert(revoked == true, "Device revocation should succeed")
        assert(registry.getDevice(id: "test-android-fp-1")?.isRevoked == true, "Device must be marked revoked")
        print("    [PASSED] TrustedDeviceRegistryTests")
        return true
    }
}
