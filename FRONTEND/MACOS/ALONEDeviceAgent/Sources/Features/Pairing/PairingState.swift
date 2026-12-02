import Foundation

public enum PairingViewState: Equatable {
    case idle
    case displayingQR(remainingSeconds: Int)
    case scanned(androidId: String)
    case pendingApproval
    case connected(brainName: String)
    case expired
    case error(String)
}
