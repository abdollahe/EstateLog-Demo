// data/storage/UserDefaultsLocalStorage.swift
import Foundation

class UserDefaultsLocalStorage: LocalStorage {

    private let defaults = UserDefaults.standard

    func putString(key: String, value: String) {
        defaults.set(value, forKey: key)
    }

    func getString(key: String) -> String? {
        defaults.string(forKey: key)
    }

    func remove(key: String) {
        defaults.removeObject(forKey: key)
    }

    func clear() {
        defaults.removeObject(forKey: "pending_entries")
    }
}