package au.com.boundless_systems.estatelog.bridge


sealed class BridgeEvent {

    // Web app JS is fully loaded and ready
    // window.AndroidBridge.onBridgeReady() was called
    // Native can now safely call evaluateJavascript()
    object BridgeReady : BridgeEvent()

    // Agent entered a field value while offline
    // window.AndroidBridge.saveOfflineEntry(fieldId, value)
    data class SaveOfflineEntry(
        val fieldId: String,   // which field — e.g. "note-field"
        val value: String      // what was typed
    ) : BridgeEvent()

    // Web app successfully synced an entry to the backend
    // window.AndroidBridge.markAsSynced(entryId)
    // Native should delete this entry from DataStore
    data class MarkAsSynced(
        val entryId: String    // which pending entry to delete
    ) : BridgeEvent()
}