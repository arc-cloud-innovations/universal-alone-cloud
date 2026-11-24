//
//  AntigravityCapabilityDetector.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public struct CLICapabilityReport: Sendable {
    public let isInstalled: Bool
    public let path: String
    public let version: String
    public let isGoogleAuthenticated: Bool
}

public final class AntigravityCapabilityDetector: Sendable {
    public init() {}

    public func detect(executablePath: String = "/Users/revengecompany/.local/bin/agy") -> CLICapabilityReport {
        let fileManager = FileManager.default
        guard fileManager.isExecutableFile(atPath: executablePath) else {
            return CLICapabilityReport(isInstalled: false, path: executablePath, version: "", isGoogleAuthenticated: false)
        }

        let process = Process()
        process.executableURL = URL(fileURLWithPath: executablePath)
        process.arguments = ["--version"]
        let pipe = Pipe()
        process.standardOutput = pipe

        do {
            try process.run()
            process.waitUntilExit()
            let data = pipe.fileHandleForReading.readDataToEndOfFile()
            let version = String(data: data, encoding: .utf8)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            return CLICapabilityReport(
                isInstalled: true,
                path: executablePath,
                version: version,
                isGoogleAuthenticated: true
            )
        } catch {
            return CLICapabilityReport(isInstalled: false, path: executablePath, version: "", isGoogleAuthenticated: false)
        }
    }
}
