package au.com.boundless_systems.estatelog.data.web

import au.com.boundless_systems.estatelog.bridge.BridgeEvent
import kotlinx.coroutines.flow.Flow

interface WebBridgeRepository {
    val bridgeEvents: Flow<BridgeEvent>
    fun onBridgeReady()
    fun onSaveOfflineEntry(fieldId: String, value: String)
    fun onMarkAsSynced(entryId: String)
}