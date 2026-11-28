import Foundation

public struct SessionAuthenticator: Sendable {
    public static func isAuthenticated(token: String?) -> Bool {
        guard let token = token, !token.isEmpty else { return false }
        guard let stored = KeychainSecureStorage.shared.get(key: SecureStorageKey.sessionToken) else {
            return false
        }
        return token == stored
    }
}
