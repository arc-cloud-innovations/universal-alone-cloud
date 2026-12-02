import Foundation
import Network

public final class NetworkReachability: @unchecked Sendable {
    public static let shared = NetworkReachability()
    private let monitor = NWPathMonitor()
    public private(set) var isReachable = true

    private init() {
        monitor.pathUpdateHandler = { [weak self] path in
            self?.isReachable = (path.status == .satisfied)
        }
        let queue = DispatchQueue(label: "com.alone.network.reachability")
        monitor.start(queue: queue)
    }
}
