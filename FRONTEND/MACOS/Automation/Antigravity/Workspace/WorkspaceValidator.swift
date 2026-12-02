//
//  WorkspaceValidator.swift
//  ALONE-macOS — Antigravity Integration
//

import Foundation

public struct RegisteredProject: Codable, Sendable {
    public let projectId: String
    public let name: String
    public let workspacePath: String
    public let platform: String
    public let language: String
    public let accessStatus: String
}

public final class WorkspaceValidator: Sendable {
    private let authorizedRoots: [String]

    public init(authorizedRoots: [String] = ["/Users/revengecompany/AndroidStudioProjects/ARC CLOUD/ALONE"]) {
        self.authorizedRoots = authorizedRoots.map { URL(fileURLWithPath: $0).standardized.path }
    }

    public func isAuthorized(path: String) -> Bool {
        let std = URL(fileURLWithPath: path).standardized.path
        return authorizedRoots.contains { root in
            std == root || std.hasPrefix(root + "/")
        }
    }
}
