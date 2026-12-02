import Foundation

public struct PairingPayloadTests {
    public static func run() -> Bool {
        print("  - Running PairingPayloadTests...")
        let payload = PairingPayload(
            deviceId: "mac-agent-test1234",
            deviceName: "TestMacBook",
            sessionId: "sess-1234",
            nonce: "nonce-998877",
            endpoints: ["http://192.168.1.50:8765"],
            capabilities: ["mac.status", "mac.notify"],
            createdAt: DateProvider.currentTimestampMillis(),
            expiresAt: PairingExpiryManager.computeExpiry()
        )

        let json = payload.toJsonString()
        assert(!json.isEmpty, "JSON output should not be empty")
        assert(json.contains("STONE_NEXUS"), "Payload must contain protocol name")
        assert(json.contains("mac-agent-test1234"), "Payload must contain deviceId")

        // Validation test
        let err = PairingPayloadValidator.validate(payload: payload)
        assert(err == nil, "Valid payload should pass validation")
        print("    [PASSED] PairingPayloadTests")
        return true
    }
}
