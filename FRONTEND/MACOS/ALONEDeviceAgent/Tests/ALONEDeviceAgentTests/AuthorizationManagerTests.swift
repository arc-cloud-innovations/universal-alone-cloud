import Foundation

public struct AuthorizationManagerTests {
    public static func run() -> Bool {
        print("  - Running AuthorizationManagerTests...")
        let scopes = ["device.status.read", "app.launch"]
        AuthorizationManager.shared.storeGrantedScopes(scopes)

        assert(AuthorizationManager.shared.isScopeAuthorized("device.status.read"), "device.status.read should be authorized")
        assert(!AuthorizationManager.shared.isScopeAuthorized("mac.clipboard.read"), "mac.clipboard.read should be denied (Default-Deny)")
        print("    [PASSED] AuthorizationManagerTests")
        return true
    }
}
