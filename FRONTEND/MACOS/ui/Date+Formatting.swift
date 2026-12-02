import Foundation

extension Date {
    public func formattedNexus() -> String {
        let fmt = DateFormatter()
        fmt.dateStyle = .medium
        fmt.timeStyle = .medium
        return fmt.string(from: self)
    }
}
