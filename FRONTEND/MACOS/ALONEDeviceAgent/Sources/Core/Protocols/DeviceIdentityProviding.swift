import Foundation

public protocol DeviceIdentityProviding: AnyObject, Sendable {
    var deviceId: String { get }
    var deviceName: String { get }
    var platform: String { get }
    var osVersion: String { get }
    var publicKeyBase64: String { get }
    var fingerprint: String { get }
    func sign(dataString: String) -> String
    func exportIdentity() -> DeviceIdentityModel
}
