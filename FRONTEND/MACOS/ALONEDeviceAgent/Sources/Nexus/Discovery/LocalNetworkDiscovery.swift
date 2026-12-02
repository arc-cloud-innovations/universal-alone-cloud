import Foundation

public final class LocalNetworkDiscovery: Sendable {
    public static let shared = LocalNetworkDiscovery()

    private init() {}

    public func getLocalIPAddresses() -> [String] {
        var addresses = [String]()
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let firstAddr = ifaddr else { return ["127.0.0.1"] }
        defer { freeifaddrs(ifaddr) }

        for ptr in sequence(first: firstAddr, next: { $0.pointee.ifa_next }) {
            let interface = ptr.pointee
            let addrFamily = interface.ifa_addr.pointee.sa_family
            if addrFamily == UInt8(AF_INET) {
                var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
                getnameinfo(interface.ifa_addr, socklen_t(interface.ifa_addr.pointee.sa_len),
                            &hostname, socklen_t(hostname.count),
                            nil, socklen_t(0), NI_NUMERICHOST)
                let ip = String(cString: hostname)
                if !ip.hasPrefix("127.") && !ip.isEmpty {
                    addresses.append(ip)
                }
            }
        }
        return addresses.isEmpty ? ["127.0.0.1"] : addresses
    }

    public func getEndpoints(port: UInt16 = 8765) -> [String] {
        let ips = getLocalIPAddresses()
        return ips.map { "http://\($0):\(port)" }
    }
}
