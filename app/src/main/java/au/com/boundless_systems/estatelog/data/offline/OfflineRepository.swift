
protocol OfflineRepository {
    func save(entry: PendingEntry) async
    func getPendingEntries() async -> [PendingEntry]
    func delete(entryId: String) async
    func clear() async
}