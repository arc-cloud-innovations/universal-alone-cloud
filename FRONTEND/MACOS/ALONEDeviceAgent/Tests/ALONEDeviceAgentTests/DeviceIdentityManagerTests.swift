import Foundation

public struct DeviceIdentityManagerTests {
    public static func run() -> Bool {
        print("  - Running DeviceIdentityManagerTests...")
        let manager = DeviceIdentityManager.shared
        assert(!manager.deviceId.isEmpty, "Device ID should not be empty")
        assert(manager.deviceId.hasPrefix("mac-agent-"), "Device ID should prefix with mac-agent-")
        assert(manager.fingerprint.hasPrefix("SHA256:"), "Fingerprint must start with SHA256:")
        assert(!manager.publicKeyBase64.isEmpty, "Public key base64 should not be empty")

        let challenge = "test-challenge-nonce-001"
        let sig = manager.sign(dataString: challenge)
        assert(!sig.isEmpty, "Signature must not be empty")

        let verified = SignatureVerifier.verify(
            data: challenge.data(using: .utf8)!,
            signatureBase64: sig,
            publicKeyBase64: manager.publicKeyBase64
        )
        assert(verified, "Digital signature must verify against public key")
        print("    [PASSED] DeviceIdentityManagerTests")
        return true
    }
}
