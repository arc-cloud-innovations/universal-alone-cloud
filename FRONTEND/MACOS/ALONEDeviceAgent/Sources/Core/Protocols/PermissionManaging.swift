import Foundation

public protocol PermissionManaging: AnyObject, Sendable {
    func getGrantedScopes() -> [String]
    func isScopeAuthorized(_ scope: String) -> Bool
    func storeGrantedScopes(_ scopes: [String])
    func revokeAllPermissions()
}
