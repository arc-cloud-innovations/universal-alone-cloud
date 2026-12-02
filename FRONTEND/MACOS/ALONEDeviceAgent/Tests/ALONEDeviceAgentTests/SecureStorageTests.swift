import Foundation

public struct SecureStorageTests {
    public static func run() -> Bool {
        print("  - Running SecureStorageTests...")
        let storage = KeychainSecureStorage.shared
        let key = "test_nexus_secure_key"
        let val = "secret-token-xyz-999"

        let saved = storage.save(key: key, value: val)
        assert(saved == true, "Key should be saved to Keychain")

        let retrieved = storage.get(key: key)
        assert(retrieved == val, "Retrieved value should match stored value")

        let deleted = storage.delete(key: key)
        assert(deleted == true, "Key should be deleted from Keychain")
        assert(storage.get(key: key) == nil, "Deleted key should return nil")
        print("    [PASSED] SecureStorageTests")
        return true
    }
}
