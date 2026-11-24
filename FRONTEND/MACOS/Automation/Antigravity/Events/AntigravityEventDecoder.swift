//
//  AntigravityEventDecoder.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public enum AloneAgentEventType: String, Sendable {
    case initSession = "ANTIGRAVITY_INIT"
    case thinking = "ANTIGRAVITY_AGENT_THINKING"
    case response = "ANTIGRAVITY_AGENT_RESPONSE"
    case toolStarted = "ANTIGRAVITY_TOOL_STARTED"
    case toolCompleted = "ANTIGRAVITY_TOOL_COMPLETED"
    case checkpoint = "ANTIGRAVITY_CHECKPOINT"
    case result = "ANTIGRAVITY_RESULT"
    case error = "ANTIGRAVITY_ERROR"
}

public struct AloneDecodedEvent: Sendable {
    public let eventType: AloneAgentEventType
    public let conversationId: String
    public let stepIndex: Int?
    public let textDelta: String?
    public let response: String?
    public let status: String?
    public let raw: [String: Any]?

    public init(
        eventType: AloneAgentEventType,
        conversationId: String,
        stepIndex: Int? = nil,
        textDelta: String? = nil,
        response: String? = nil,
        status: String? = nil,
        raw: [String: Any]? = nil
    ) {
        self.eventType = eventType
        self.conversationId = conversationId
        self.stepIndex = stepIndex
        self.textDelta = textDelta
        self.response = response
        self.status = status
        self.raw = raw
    }
}

public final class AntigravityEventDecoder: Sendable {
    public init() {}

    public func decodeLine(_ line: String) -> AloneDecodedEvent? {
        let trimmed = line.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.hasPrefix("{"),
              let data = trimmed.data(using: .utf8),
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }

        let event = json["event"] as? String ?? ""

        if event == "init" {
            let convId = json["conversation_id"] as? String ?? ""
            return AloneDecodedEvent(eventType: .initSession, conversationId: convId, raw: json)
        } else if event == "step_update" {
            let step = json["step_update"] as? [String: Any] ?? [:]
            let convId = step["conversation_id"] as? String ?? json["conversation_id"] as? String ?? ""
            let stepIndex = step["step_index"] as? Int
            let stepType = step["step_type"] as? String ?? ""
            let delta = step["text_delta"] as? String
            let state = step["state"] as? String ?? ""

            let aloneType: AloneAgentEventType = (stepType == "tool") ?
                (state == "ACTIVE" ? .toolStarted : .toolCompleted) :
                (stepType == "user_input" ? .checkpoint : .response)

            return AloneDecodedEvent(
                eventType: aloneType,
                conversationId: convId,
                stepIndex: stepIndex,
                textDelta: delta,
                raw: json
            )
        } else if event == "result" {
            let res = json["result"] as? [String: Any] ?? [:]
            let convId = res["conversation_id"] as? String ?? json["conversation_id"] as? String ?? ""
            let status = res["status"] as? String ?? "SUCCESS"
            let response = res["response"] as? String ?? ""
            return AloneDecodedEvent(
                eventType: status == "SUCCESS" ? .result : .error,
                conversationId: convId,
                response: response,
                status: status,
                raw: json
            )
        }

        return nil
    }
}
