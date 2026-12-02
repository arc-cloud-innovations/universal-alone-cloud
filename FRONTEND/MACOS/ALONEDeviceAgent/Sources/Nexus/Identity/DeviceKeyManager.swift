import Foundation
import CryptoKit

public final class DeviceKeyManager: @unchecked Sendable {
    public static let shared = DeviceKeyManager()
    private let storageKey = SecureStorageKey.privateKey

    private init() {}

    public func getOrCreatePrivateKey() -> P256.Signing.PrivateKey {
        if let stored = KeychainSecureStorage.shared.get(key: storageKey),
           let key = CryptoProvider.loadPrivateKey(rawPEMOrBase64: stored) {
            return key
        }
        let newKey = CryptoProvider.generatePrivateKey()
        let rawBase64 = CryptoProvider.exportRawPrivateKey(newKey)
        _ = KeychainSecureStorage.shared.save(key: storageKey, value: rawBase64)
        return newKey
    }

    public func deletePrivateKey() {
        _ = KeychainSecureStorage.shared.delete(key: storageKey)
    }
}
