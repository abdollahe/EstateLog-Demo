package au.com.boundless_systems.estatelog.data.storage

// Simple key-value storage interface
// Knows nothing about PendingEntry or CRM domain
interface LocalStorage {
    suspend fun putString(key: String, value: String)
    suspend fun getString(key: String): String?
    suspend fun remove(key: String)
    suspend fun clear()
}