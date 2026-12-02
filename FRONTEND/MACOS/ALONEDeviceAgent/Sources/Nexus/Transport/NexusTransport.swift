import Foundation
import Network

public final class NexusTransport: ConnectionManaging, @unchecked Sendable {
    public static let shared = NexusTransport()

    private var listener: NWListener?
    private let queue = DispatchQueue(label: "com.alone.nexus.transport", qos: .userInitiated)
    public private(set) var listeningPort: UInt16 = 8765

    public var status: ConnectionStatus {
        ConnectionStateStore.shared.status
    }

    private init() {}

    public func startListener(port: UInt16 = 8765) throws {
        stopListener()
        self.listeningPort = port

        let params = TLSConnectionManager.createParameters()
        guard let nwPort = NWEndpoint.Port(rawValue: port) else {
            throw ConnectionError.portUnavailable(Int(port))
        }

        let l = try NWListener(using: params, on: nwPort)
        l.stateUpdateHandler = { state in
            switch state {
            case .ready:
                print("[STONE Nexus 1.0] Transport listener READY on port \(port)")
            case .failed(let err):
                print("[STONE Nexus 1.0] Transport listener FAILED: \(err)")
            case .cancelled:
                print("[STONE Nexus 1.0] Transport listener CANCELLED")
            default:
                break
            }
        }

        l.newConnectionHandler = { [weak self] connection in
            self?.handleNewConnection(connection)
        }

        l.start(queue: queue)
        self.listener = l
    }

    public func stopListener() {
        listener?.cancel()
        listener = nil
    }

    public func disconnect() {
        SessionManager.shared.disconnect()
    }

    private func handleNewConnection(_ connection: NWConnection) {
        connection.start(queue: queue)
        receiveData(from: connection)
    }

    private func receiveData(from connection: NWConnection) {
        connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] data, _, isComplete, error in
            guard let self = self else { return }
            if let data = data, !data.isEmpty, let requestStr = String(data: data, encoding: .utf8) {
                self.processHttpRequest(connection: connection, rawRequest: requestStr)
            } else if isComplete || error != nil {
                connection.cancel()
            }
        }
    }

    private func processHttpRequest(connection: NWConnection, rawRequest: String) {
        let lines = rawRequest.components(separatedBy: "\r\n")
        guard let requestLine = lines.first else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Malformed Request\"}")
            return
        }

        let parts = requestLine.components(separatedBy: " ")
        guard parts.count >= 2 else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Malformed Request Line\"}")
            return
        }

        let method = parts[0]
        let path = parts[1]

        var headers = [String: String]()
        var bodyStartIndex = 0
        for (idx, line) in lines.enumerated() {
            if idx == 0 { continue }
            if line.isEmpty {
                bodyStartIndex = idx + 1
                break
            }
            let headerParts = line.split(separator: ":", maxSplits: 1).map(String.init)
            if headerParts.count == 2 {
                headers[headerParts[0].trimmingCharacters(in: .whitespaces).lowercased()] =
                    headerParts[1].trimmingCharacters(in: .whitespaces)
            }
        }

        let body = lines[bodyStartIndex...].joined(separator: "\r\n")

        switch (method, path) {
        case ("GET", "/api/v1/nexus/status"), ("GET", "/nexus/v1/status"), ("GET", "/status"):
            handleStatus(connection: connection)

        case ("GET", "/api/v1/nexus/qr"), ("GET", "/nexus/v1/qr"):
            handleQr(connection: connection)

        case ("POST", "/api/v1/nexus/pair"), ("POST", "/nexus/v1/pairing/request"):
            handlePairingRequest(connection: connection, body: body)

        case ("POST", "/api/v1/nexus/pair/confirm"), ("POST", "/nexus/v1/pairing/confirm"):
            handlePairingConfirm(connection: connection, body: body)

        case ("POST", "/api/v1/nexus/execute"), ("POST", "/nexus/v1/operation"):
            handleOperation(connection: connection, headers: headers, body: body)

        case ("POST", "/api/v1/nexus/revoke"), ("POST", "/nexus/v1/session/revoke"):
            handleRevocation(connection: connection, headers: headers)

        case ("POST", "/nexus/v1/session/disconnect"), ("POST", "/api/v1/nexus/disconnect"):
            handleDisconnect(connection: connection, headers: headers)

        default:
            sendResponse(connection: connection, statusCode: 404, body: "{\"error\":\"Not Found\"}")
        }
    }

    private func handleQr(connection: NWConnection) {
        if PairingSessionManager.shared.activeSession == nil || PairingSessionManager.shared.activeSession?.isExpired == true {
            let endpoints = LocalNetworkDiscovery.shared.getEndpoints(port: listeningPort)
            PairingCoordinator.shared.startNewPairingSession(endpoints: endpoints)
        }

        let session = PairingSessionManager.shared.activeSession
        let identity = DeviceIdentityManager.shared
        let endpoints = LocalNetworkDiscovery.shared.getEndpoints(port: listeningPort)
        if let s = session {
            let payload = PairingPayload(
                deviceId: identity.deviceId,
                deviceName: identity.deviceName,
                platform: identity.platform,
                sessionId: s.sessionId,
                nonce: s.nonce,
                endpoints: endpoints,
                capabilities: CapabilityCatalog.shared.allCapabilities.map { $0.identifier },
                createdAt: s.createdAt,
                expiresAt: s.expiresAt
            )
            sendResponse(connection: connection, statusCode: 200, body: payload.toJsonString())
        } else {
            sendResponse(connection: connection, statusCode: 500, body: "{\"error\":\"No active pairing session\"}")
        }
    }

    private func handleStatus(connection: NWConnection) {
        let identity = DeviceIdentityManager.shared
        let session = SessionManager.shared
        let resp: [String: Any] = [
            "deviceId": identity.deviceId,
            "deviceName": identity.deviceName,
            "platform": identity.platform,
            "osVersion": identity.osVersion,
            "status": "ONLINE",
            "connectionStatus": ConnectionStateStore.shared.status.rawValue,
            "fingerprint": identity.fingerprint,
            "connectedBrain": session.connectedBrainName ?? "None",
            "protocolVersion": "1.0",
            "timestamp": DateProvider.currentTimestampMillis()
        ]

        if let data = try? JSONSerialization.data(withJSONObject: resp),
           let jsonStr = String(data: data, encoding: .utf8) {
            sendResponse(connection: connection, statusCode: 200, body: jsonStr)
        } else {
            sendResponse(connection: connection, statusCode: 500, body: "{\"error\":\"Serialization Failed\"}")
        }
    }

    private func handlePairingRequest(connection: NWConnection, body: String) {
        guard let req = NexusMessageDecoder.decodeFromString(PairingInitiationRequest.self, from: body) else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Invalid PairingInitiationRequest\"}")
            return
        }

        guard let active = PairingSessionManager.shared.activeSession, active.sessionId == req.sessionId else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Invalid or mismatched sessionId\"}")
            return
        }

        if active.isExpired {
            PairingSessionManager.shared.updateStatus(.expired)
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Pairing session expired\"}")
            return
        }

        PairingSessionManager.shared.updateStatus(.pendingApproval, androidDeviceId: req.androidDeviceId)

        let proof = IdentityRegistration.createRegistrationProof(
            sessionId: req.sessionId,
            androidNonce: req.androidNonce,
            identity: DeviceIdentityManager.shared
        )

        let resp: [String: Any] = [
            "status": "PAIRING_REQUESTED",
            "proof": proof
        ]

        if let data = try? JSONSerialization.data(withJSONObject: resp),
           let jsonStr = String(data: data, encoding: .utf8) {
            sendResponse(connection: connection, statusCode: 200, body: jsonStr)
        } else {
            sendResponse(connection: connection, statusCode: 500, body: "{\"error\":\"Failed to encode proof\"}")
        }
    }

    private func handlePairingConfirm(connection: NWConnection, body: String) {
        guard let confirm = NexusMessageDecoder.decodeFromString(PairingConfirmationRequest.self, from: body) else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Invalid PairingConfirmationRequest\"}")
            return
        }

        guard let active = PairingSessionManager.shared.activeSession, active.sessionId == confirm.sessionId else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Session expired or invalid\"}")
            return
        }

        // Establish session
        SessionManager.shared.establishSession(
            token: confirm.sessionToken,
            scopes: confirm.grantedScopes,
            brainName: confirm.androidBrainName,
            brainFingerprint: confirm.androidBrainFingerprint
        )

        // Register in TrustedDeviceRegistry
        let trusted = TrustedDevice(
            deviceId: confirm.androidBrainFingerprint,
            name: confirm.androidBrainName,
            platform: "Android",
            fingerprint: confirm.androidBrainFingerprint,
            pairedAt: DateProvider.currentTimestampMillis(),
            lastSeenAt: DateProvider.currentTimestampMillis(),
            grantedScopes: confirm.grantedScopes
        )
        TrustedDeviceRegistry.shared.registerDevice(trusted)

        sendResponse(connection: connection, statusCode: 200, body: "{\"status\":\"APPROVED\",\"message\":\"Connected\"}")
    }

    private func handleOperation(connection: NWConnection, headers: [String: String], body: String) {
        let reqToken = headers["x-nexus-session-token"] ?? headers["x-nexus-token"]
        guard let token = reqToken, SessionAuthenticator.isAuthenticated(token: token) else {
            sendResponse(connection: connection, statusCode: 401, body: "{\"error\":\"Unauthorized: Invalid or revoked session token\"}")
            return
        }

        guard let opReq = NexusMessageDecoder.decodeFromString(OperationRequest.self, from: body) else {
            sendResponse(connection: connection, statusCode: 400, body: "{\"error\":\"Invalid OperationRequest\"}")
            return
        }

        let granted = SessionManager.shared.grantedScopes
        let result = MacActionDispatcher.shared.execute(
            operationId: opReq.operationId,
            capability: opReq.capability,
            parameters: opReq.parameters,
            grantedScopes: granted
        )

        let statusCode = result.success ? 200 : 403
        if let resStr = NexusMessageEncoder.encodeToString(result) as String?, !resStr.isEmpty {
            sendResponse(connection: connection, statusCode: statusCode, body: resStr)
        } else {
            sendResponse(connection: connection, statusCode: 500, body: "{\"error\":\"Execution encoding failed\"}")
        }
    }

    private func handleRevocation(connection: NWConnection, headers: [String: String]) {
        let reqToken = headers["x-nexus-session-token"] ?? headers["x-nexus-token"]
        guard let token = reqToken, SessionAuthenticator.isAuthenticated(token: token) else {
            sendResponse(connection: connection, statusCode: 401, body: "{\"error\":\"Unauthorized\"}")
            return
        }

        RevocationManager.shared.revokeAllAccess()
        sendResponse(connection: connection, statusCode: 200, body: "{\"status\":\"REVOKED\",\"message\":\"Session revoked\"}")
    }

    private func handleDisconnect(connection: NWConnection, headers: [String: String]) {
        let reqToken = headers["x-nexus-session-token"] ?? headers["x-nexus-token"]
        guard let token = reqToken, SessionAuthenticator.isAuthenticated(token: token) else {
            sendResponse(connection: connection, statusCode: 401, body: "{\"error\":\"Unauthorized\"}")
            return
        }

        SessionManager.shared.disconnect()
        sendResponse(connection: connection, statusCode: 200, body: "{\"status\":\"DISCONNECTED\",\"message\":\"Session disconnected\"}")
    }

    private func sendResponse(connection: NWConnection, statusCode: Int, body: String) {
        let statusText = (statusCode == 200) ? "OK" : (statusCode == 400 ? "Bad Request" : (statusCode == 401 ? "Unauthorized" : (statusCode == 403 ? "Forbidden" : "Not Found")))
        let http = """
        HTTP/1.1 \(statusCode) \(statusText)\r
        Content-Type: application/json; charset=utf-8\r
        Content-Length: \(body.utf8.count)\r
        Connection: close\r
        Access-Control-Allow-Origin: *\r
        Access-Control-Allow-Methods: GET, POST, OPTIONS\r
        Access-Control-Allow-Headers: *\r
        \r
        \(body)
        """

        if let data = http.data(using: .utf8) {
            connection.send(content: data, contentContext: .finalMessage, isComplete: true, completion: .contentProcessed({ _ in
                connection.cancel()
            }))
        } else {
            connection.cancel()
        }
    }
}
