import Foundation

public final class NetworkClient: Sendable {
    public static let shared = NetworkClient()

    private init() {}

    public func get(url: URL) async throws -> (Data, URLResponse) {
        try await URLSession.shared.data(from: url)
    }
}
