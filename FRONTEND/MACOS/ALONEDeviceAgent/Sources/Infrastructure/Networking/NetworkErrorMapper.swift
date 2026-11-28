import Foundation

public struct NetworkErrorMapper: Sendable {
    public static func mapToALONEError(_ error: Error) -> ALONEError {
        if let alone = error as? ALONEError { return alone }
        return .transportFailure(error.localizedDescription)
    }
}
