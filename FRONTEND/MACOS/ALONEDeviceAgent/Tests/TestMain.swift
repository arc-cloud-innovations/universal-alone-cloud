import Foundation

@main
struct TestMain {
    static func main() {
        print("\n==================================================")
        print("ALONE Device Agent + STONE Nexus 1.0 - Test Suite")
        print("UNIVERSAL CLOUD INNOVATIONS PRIVATE LIMITED")
        print("==================================================\n")

        var passed = 0
        var total = 0

        func executeTest(_ name: String, block: () -> Bool) {
            total += 1
            if block() {
                passed += 1
            } else {
                print("    [FAILED] \(name)")
            }
        }

        print("[UNIT TESTS - Core & Security & Nexus]")
        executeTest("DeviceIdentityManagerTests", block: DeviceIdentityManagerTests.run)
        executeTest("PairingPayloadTests", block: PairingPayloadTests.run)
        executeTest("PairingExpiryTests", block: PairingExpiryTests.run)
        executeTest("PairingReplayGuardTests", block: PairingReplayGuardTests.run)
        executeTest("AuthorizationManagerTests", block: AuthorizationManagerTests.run)
        executeTest("TrustedDeviceRegistryTests", block: TrustedDeviceRegistryTests.run)
        executeTest("ConnectionStateTests", block: ConnectionStateTests.run)
        executeTest("SecureStorageTests", block: SecureStorageTests.run)

        print("\n[INTEGRATION TESTS]")
        executeTest("PairingFlowTests", block: PairingFlowTests.run)
        executeTest("ConnectionLifecycleTests", block: ConnectionLifecycleTests.run)
        executeTest("RevocationTests", block: RevocationTests.run)

        print("\n==================================================")
        print("TEST RESULTS: \(passed)/\(total) Passed (\(Int(Double(passed)/Double(total)*100))%)")
        print("==================================================\n")

        if passed == total {
            exit(0)
        } else {
            exit(1)
        }
    }
}
