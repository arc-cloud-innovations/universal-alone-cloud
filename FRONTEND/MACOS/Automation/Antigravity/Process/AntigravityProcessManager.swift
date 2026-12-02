//
//  AntigravityProcessManager.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public final class AntigravityProcessManager: @unchecked Sendable {
    private let config: AntigravityConfiguration
    private var process: Process?
    private var stdinPipe: Pipe?
    private var stdoutPipe: Pipe?
    private var stderrPipe: Pipe?
    private let decoder = AntigravityEventDecoder()
    private let lock = NSLock()

    public var isRunning: Bool {
        lock.lock()
        defer { lock.unlock() }
        return process?.isRunning ?? false
    }

    public init(config: AntigravityConfiguration = .default) {
        self.config = config
    }

    public func start(in workspaceURL: URL) throws {
        lock.lock()
        defer { lock.unlock() }

        if let p = process, p.isRunning {
            return
        }

        let p = Process()
        p.executableURL = URL(fileURLWithPath: config.executablePath)
        p.arguments = [
            "--input-format", config.inputFormat,
            "--output-format", config.outputFormat
        ]
        p.currentDirectoryURL = workspaceURL

        let stdin = Pipe()
        let stdout = Pipe()
        let stderr = Pipe()

        p.standardInput = stdin
        p.standardOutput = stdout
        p.standardError = stderr

        self.process = p
        self.stdinPipe = stdin
        self.stdoutPipe = stdout
        self.stderrPipe = stderr

        try p.run()
    }

    public func executePrompt(
        _ prompt: String,
        onEvent: @escaping @Sendable (AloneDecodedEvent) -> Void
    ) async throws -> AloneDecodedEvent {
        guard isRunning, let stdin = stdinPipe, let stdout = stdoutPipe else {
            throw NSError(domain: "ALONE.Antigravity", code: 500, userInfo: [NSLocalizedDescriptionKey: "Process not running"])
        }

        let payload: [String: Any] = [
            "event": "user",
            "message": ["content": prompt]
        ]
        let jsonData = try JSONSerialization.data(withJSONObject: payload)
        var lineData = jsonData
        lineData.append(0x0A) // newline

        stdin.fileHandleForWriting.write(lineData)

        let reader = stdout.fileHandleForReading

        return try await withCheckedThrowingContinuation { continuation in
            DispatchQueue.global(qos: .userInitiated).async { [decoder = self.decoder] in
                var buffer = Data()
                var finalResult: AloneDecodedEvent?

                while true {
                    let chunk = reader.availableData
                    if chunk.isEmpty {
                        break
                    }
                    buffer.append(chunk)

                    while let range = buffer.range(of: Data([0x0A])) {
                        let lineData = buffer.subdata(in: buffer.startIndex..<range.lowerBound)
                        buffer.removeSubrange(buffer.startIndex...range.lowerBound)

                        if let lineStr = String(data: lineData, encoding: .utf8),
                           let event = decoder.decodeLine(lineStr) {
                            onEvent(event)
                            if event.eventType == .result || event.eventType == .error {
                                finalResult = event
                                break
                            }
                        }
                    }

                    if let res = finalResult {
                        continuation.resume(returning: res)
                        return
                    }
                }

                if let res = finalResult {
                    continuation.resume(returning: res)
                } else {
                    continuation.resume(throwing: NSError(domain: "ALONE.Antigravity", code: 504, userInfo: [NSLocalizedDescriptionKey: "Stream closed before result"]))
                }
            }
        }
    }

    public func terminate() {
        lock.lock()
        defer { lock.unlock() }
        if let p = process, p.isRunning {
            p.terminate()
        }
        process = nil
        stdinPipe = nil
        stdoutPipe = nil
        stderrPipe = nil
    }
}
