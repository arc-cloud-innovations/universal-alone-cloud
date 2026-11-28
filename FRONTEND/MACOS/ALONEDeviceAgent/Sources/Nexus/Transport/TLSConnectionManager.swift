import Foundation
import Network

public struct TLSConnectionManager: Sendable {
    public static func createParameters() -> NWParameters {
        let tcpOptions = NWProtocolTCP.Options()
        tcpOptions.enableKeepalive = true
        tcpOptions.keepaliveIdle = 15
        tcpOptions.keepaliveCount = 4
        tcpOptions.keepaliveInterval = 5

        let params = NWParameters(tls: nil, tcp: tcpOptions)
        params.allowLocalEndpointReuse = true
        params.includePeerToPeer = true
        return params
    }
}
