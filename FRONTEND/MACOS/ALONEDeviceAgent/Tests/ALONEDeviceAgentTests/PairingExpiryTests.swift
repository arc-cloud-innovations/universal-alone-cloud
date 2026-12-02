import Foundation

public struct PairingExpiryTests {
    public static func run() -> Bool {
        print("  - Running PairingExpiryTests...")
        let now = DateProvider.currentTimestampMillis()
        let futureExpiry = now + 300_000
        let pastExpiry = now - 5_000

        assert(!PairingExpiryManager.isExpired(expiresAt: futureExpiry), "Future expiry should not be expired")
        assert(PairingExpiryManager.isExpired(expiresAt: pastExpiry), "Past expiry should be expired")

        let rem = PairingExpiryManager.remainingSeconds(expiresAt: futureExpiry)
        assert(rem > 290 && rem <= 300, "Remaining seconds should be around 300")
        print("    [PASSED] PairingExpiryTests")
        return true
    }
}
