//
//  AntigravityConfiguration.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public struct AntigravityConfiguration: Sendable {
    public let executablePath: String
    public let defaultWorkspace: String
    public let inputFormat: String
    public let outputFormat: String
    public let defaultTimeoutSeconds: TimeInterval

    public init(
        executablePath: String = "/Users/revengecompany/.local/bin/agy",
        defaultWorkspace: String = "/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE",
        inputFormat: String = "stream-json",
        outputFormat: String = "stream-json",
        defaultTimeoutSeconds: TimeInterval = 120.0
    ) {
        self.executablePath = executablePath
        self.defaultWorkspace = defaultWorkspace
        self.inputFormat = inputFormat
        self.outputFormat = outputFormat
        self.defaultTimeoutSeconds = defaultTimeoutSeconds
    }

    public static let `default` = AntigravityConfiguration()
}
