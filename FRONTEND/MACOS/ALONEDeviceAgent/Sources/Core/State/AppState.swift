import Foundation

public final class AppState: ObservableObject, @unchecked Sendable {
    public static let shared = AppState()

    @Published public var selectedNavigation: String = "dashboard"
    @Published public var isFirstLaunch: Bool = false
    @Published public var lastErrorMessage: String?

    private init() {}
}
