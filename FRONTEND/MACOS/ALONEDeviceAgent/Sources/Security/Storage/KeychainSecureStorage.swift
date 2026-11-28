import Foundation

public final class KeychainSecureStorage: SecureStorageProviding, @unchecked Sendable {
    public static let shared = KeychainSecureStorage()
    
    private let storageDir: URL
    private let lock = NSLock()

    private init() {
        let appSupport = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        self.storageDir = appSupport.appendingPathComponent("com.alone.deviceagent", isDirectory: true)
        try? FileManager.default.createDirectory(at: storageDir, withIntermediateDirectories: true, attributes: [
            .posixPermissions: 0o700
        ])
    }

    private func fileUrl(for key: String) -> URL {
        let safeKey = key.replacingOccurrences(of: "/", with: "_")
        return storageDir.appendingPathComponent("\(safeKey).sec")
    }

    public func save(key: String, value: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let data = value.data(using: .utf8) else { return false }
        let url = fileUrl(for: key)
        do {
            try data.write(to: url, options: [.atomic])
            try FileManager.default.setAttributes([.posixPermissions: 0o600], ofItemAtPath: url.path)
            return true
        } catch {
            return false
        }
    }

    public func get(key: String) -> String? {
        lock.lock()
        defer { lock.unlock() }
        let url = fileUrl(for: key)
        guard FileManager.default.fileExists(atPath: url.path),
              let data = try? Data(contentsOf: url),
              let str = String(data: data, encoding: .utf8) else {
            return nil
        }
        return str
    }

    public func delete(key: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        let url = fileUrl(for: key)
        if FileManager.default.fileExists(atPath: url.path) {
            try? FileManager.default.removeItem(at: url)
        }
        return true
    }

    public func clearAll() -> Bool {
        lock.lock()
        defer { lock.unlock() }
        if let files = try? FileManager.default.contentsOfDirectory(at: storageDir, includingPropertiesForKeys: nil) {
            for f in files {
                try? FileManager.default.removeItem(at: f)
            }
        }
        return true
    }
}
