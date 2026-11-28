import Foundation

public protocol SecureStorageProviding: AnyObject, Sendable {
    func save(key: String, value: String) -> Bool
    func get(key: String) -> String?
    func delete(key: String) -> Bool
    func clearAll() -> Bool
}
