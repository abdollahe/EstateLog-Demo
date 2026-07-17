// data/offline/OfflineRepositoryImpl.swift
import Foundation

class OfflineRepositoryImpl: OfflineRepository {

    private let storage: LocalStorage
    private let key = "pending_entries"

    init(storage: LocalStorage) {
        self.storage = storage
    }

    func save(entry: PendingEntry) async {
        var current = await getPendingEntries()
        current.append(entry)
        persist(current)
    }

    func getPendingEntries() async -> [PendingEntry] {
        guard
            let json = storage.getString(key: key),
            let data = json.data(using: .utf8),
            let entries = try? JSONDecoder().decode(
                [PendingEntry].self,
                from: data
            )
        else { return [] }
        return entries
    }

    func delete(entryId: String) async {
        var current = await getPendingEntries()
        current.removeAll { $0.id == entryId }
        persist(current)
    }

    func clear() async {
        storage.remove(key: key)
    }

    // Serialise list to JSON string and persist
    // Equivalent of Gson().toJson() in Android
    private func persist(_ entries: [PendingEntry]) {
        guard
            let data = try? JSONEncoder().encode(entries),
            let json = String(data: data, encoding: .utf8)
        else { return }
        storage.putString(key: key, value: json)
    }
}