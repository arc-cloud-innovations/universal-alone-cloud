import Foundation

public protocol ConnectionManaging: AnyObject, Sendable {
    var status: ConnectionStatus { get }
    func startListener(port: UInt16) throws
    func stopListener()
    func disconnect()
}
