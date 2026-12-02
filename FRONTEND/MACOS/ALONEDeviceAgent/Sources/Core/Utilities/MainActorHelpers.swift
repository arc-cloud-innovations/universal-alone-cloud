import Foundation

public struct MainActorHelpers: Sendable {
    public static func runOnMain<T>(_ block: @escaping () -> T) {
        if Thread.isMainThread {
            _ = block()
        } else {
            DispatchQueue.main.async {
                _ = block()
            }
        }
    }
}
