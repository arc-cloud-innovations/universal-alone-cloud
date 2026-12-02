//
//  AntigravityBridge.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public final class AntigravityBridge: Sendable {
    public static let shared = AntigravityBridge()

    public let config: AntigravityConfiguration
    public let detector: AntigravityCapabilityDetector
    public let validator: WorkspaceValidator
    public let processManager: AntigravityProcessManager

    public init(config: AntigravityConfiguration = .default) {
        self.config = config
        self.detector = AntigravityCapabilityDetector()
        self.validator = WorkspaceValidator(authorizedRoots: [config.defaultWorkspace])
        self.processManager = AntigravityProcessManager(config: config)
    }

    public func executeTask(
        goal: String,
        workspacePath: String? = nil,
        onEvent: @escaping @Sendable (AloneDecodedEvent) -> Void
    ) async throws -> AloneDecodedEvent {
        let targetPath = workspacePath ?? config.defaultWorkspace
        guard validator.isAuthorized(path: targetPath) else {
            throw NSError(domain: "ALONE.Antigravity", code: 403, userInfo: [NSLocalizedDescriptionKey: "Workspace path unauthorized: \(targetPath)"])
        }

        let url = URL(fileURLWithPath: targetPath)
        if !processManager.isRunning {
            try processManager.start(in: url)
        }

        return try await processManager.executePrompt(goal, onEvent: onEvent)
    }
}
