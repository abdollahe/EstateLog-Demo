package au.com.boundless_systems.estatelog.data.offline

import java.util.UUID

// model/PendingEntry.kt
data class PendingEntry(
    // Unique identifier — used by markAsSynced
    // to delete the correct entry from DataStore
    val id: String = UUID.randomUUID().toString(),

    // Which field this value belongs to
    // matches the fieldId passed from JS
    // e.g. "note-field", "follow-up-field"
    val fieldId: String,

    // The actual value the agent typed or spoke
    val value: String,

    // When it was captured — useful for ordering
    // and debugging sync issues
    val timestamp: Long = System.currentTimeMillis(),

    // Which contact this entry belongs to
    // so the web app can route it correctly on sync
    val contactId: String? = null
)