import AppKit

public final class AppDelegate: NSObject, NSApplicationDelegate {
    public func applicationDidFinishLaunching(_ notification: Notification) {
        AppLifecycle.shared.onLaunch()
    }

    public func applicationWillTerminate(_ notification: Notification) {
        AppLifecycle.shared.onTerminate()
    }

    public func applicationShouldTerminateAfterLastWindowClosed(_ sender: NSApplication) -> Bool {
        false // Keep daemon running in background
    }
}
