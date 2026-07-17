package au.com.boundless_systems.estatelog.data.web

import au.com.boundless_systems.estatelog.bridge.BridgeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch


class WebBridgeRepositoryImpl(
    private val externalScope: CoroutineScope
) : WebBridgeRepository {
    // replay = 0 — no value replayed to new collectors
    // extraBufferCapacity = 8 — small buffer
    private val _bridgeEvents = MutableSharedFlow<BridgeEvent>(
        replay = 0,
        extraBufferCapacity = 8
    )
    override val bridgeEvents = _bridgeEvents.asSharedFlow()

    override fun onSaveOfflineEntry(fieldId: String, value: String) {
        externalScope.launch {
            _bridgeEvents.emit(
                BridgeEvent.SaveOfflineEntry(fieldId, value)
            )
        }
    }

    override fun onBridgeReady() {
        externalScope.launch {
            _bridgeEvents.emit(BridgeEvent.BridgeReady)
        }
    }

    override fun onMarkAsSynced(entryId: String) {
        externalScope.launch {
            _bridgeEvents.emit(BridgeEvent.MarkAsSynced(entryId))
        }
    }
}

// ✓ SOLVES deduplication — identical events both emitted
// ✓ No null initial value
// ✓ Correct semantics — events not state

// ❌ FAILURE SCENARIO — Zero collectors
// ViewModel is being recreated
// Old ViewModel scope cancelled
// New ViewModel not yet collecting
// JS calls saveOfflineEntry() at this exact moment
// SharedFlow has ZERO active collectors
// extraBufferCapacity only buffers when at least
// ONE collector is active
// Event is SILENTLY DROPPED
// Even with externalScope — emission completes
// but nobody receives it
// Data loss during ViewModel recreation