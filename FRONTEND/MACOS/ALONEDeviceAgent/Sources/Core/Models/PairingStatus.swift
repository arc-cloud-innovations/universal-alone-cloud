import Foundation

public enum PairingStatus: String, Codable, Equatable, Sendable {
    case idle = "IDLE"
    case displayingQR = "DISPLAYING_QR"
    case scanned = "SCANNED"
    case pendingApproval = "PENDING_APPROVAL"
    case approved = "APPROVED"
    case rejected = "REJECTED"
    case expired = "EXPIRED"

    public var description: String {
        switch self {
        case .idle: return "Idle"
        case .displayingQR: return "Displaying QR Code"
        case .scanned: return "Scanned by Android Brain"
        case .pendingApproval: return "Awaiting Owner Approval"
        case .approved: return "Pairing Approved"
        case .rejected: return "Pairing Rejected"
        case .expired: return "Pairing Session Expired"
        }
    }
}
