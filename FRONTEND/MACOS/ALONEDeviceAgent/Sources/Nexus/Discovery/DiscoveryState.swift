import Foundation

public enum DiscoveryState: Equatable, Sendable {
    case searching
    case ready([NetworkEndpoint])
    case failed(String)
}
