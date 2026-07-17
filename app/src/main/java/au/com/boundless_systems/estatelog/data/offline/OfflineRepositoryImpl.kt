package au.com.boundless_systems.estatelog.data.offline

import au.com.boundless_systems.estatelog.data.storage.LocalStorage
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken


class OfflineRepositoryImpl(
    private val storage: LocalStorage  // ← interface, not DataStore
) : OfflineRepository {

    private val PENDING_ENTRIES_KEY = "pending_entries"

    override suspend fun save(entry: PendingEntry) {
        val current = getPendingEntries()
        val updated = current + entry
        storage.putString(
            PENDING_ENTRIES_KEY,
            Gson().toJson(updated)
        )
    }

    override suspend fun getPendingEntries(): List<PendingEntry> {
        val json = storage.getString(PENDING_ENTRIES_KEY)
            ?: return emptyList()
        val type = object : TypeToken<List<PendingEntry>>() {}.type
        return Gson().fromJson(json, type) ?: emptyList()
    }

    override suspend fun delete(entryId: String) {
        val current = getPendingEntries()
        val updated = current.filter { it.id != entryId }
        storage.putString(
            PENDING_ENTRIES_KEY,
            Gson().toJson(updated)
        )
    }

    override suspend fun clear() {
        storage.remove(PENDING_ENTRIES_KEY)
    }
}