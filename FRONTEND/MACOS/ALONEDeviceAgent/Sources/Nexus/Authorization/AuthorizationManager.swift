import Foundation

public final class AuthorizationManager: PermissionManaging, @unchecked Sendable {
    public static let shared = AuthorizationManager()

    private init() {}

    public func getGrantedScopes() -> [String] {
        if !SessionManager.shared.grantedScopes.isEmpty {
            return SessionManager.shared.grantedScopes
        }
        if let stored = KeychainSecureStorage.shared.get(key: SecureStorageKey.grantedScopes) {
            return stored.split(separator: ",").map(String.init)
        }
        return []
    }

    public func isScopeAuthorized(_ scope: String) -> Bool {
        getGrantedScopes().contains(scope)
    }

    public func storeGrantedScopes(_ scopes: [String]) {
        _ = KeychainSecureStorage.shared.save(key: SecureStorageKey.grantedScopes, value: scopes.joined(separator: ","))
        SessionManager.shared.grantedScopes = scopes
    }

    public func revokeAllPermissions() {
        RevocationManager.shared.revokeAllAccess()
    }
}
