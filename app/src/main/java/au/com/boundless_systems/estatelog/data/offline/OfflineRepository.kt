package au.com.boundless_systems.estatelog.data.offline

interface OfflineRepository {
    suspend fun save(entry: PendingEntry)
    suspend fun getPendingEntries(): List<PendingEntry>
    suspend fun delete(entryId: String)
    suspend fun clear()
}