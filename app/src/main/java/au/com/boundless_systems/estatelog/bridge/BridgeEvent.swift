
// Equivalent of sealed class BridgeEvent in Kotlin
enum BridgeEvent {
    case bridgeReady
    case saveOfflineEntry(fieldId: String, value: String)
    case markAsSynced(entryId: String)
}