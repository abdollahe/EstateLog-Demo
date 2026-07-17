// bridge/WebBridgeRepositoryImpl.swift
class WebBridgeRepositoryImpl: WebBridgeRepository {

    // AsyncStream.Continuation — equivalent of Channel.UNLIMITED
    // Allows us to emit events into the stream from outside
    private var continuation: AsyncStream<BridgeEvent>.Continuation?

    // AsyncStream — equivalent of Channel.UNLIMITED receiveAsFlow()
    // Buffers events when no consumer — same guarantee
    lazy var bridgeEvents: AsyncStream<BridgeEvent> = {
        AsyncStream { continuation in
            self.continuation = continuation
        }
    }()

    func onBridgeReady() {
        continuation?.yield(.bridgeReady)
    }

    func onSaveOfflineEntry(fieldId: String, value: String) {
        continuation?.yield(
            .saveOfflineEntry(fieldId: fieldId, value: value)
        )
    }

    func onMarkAsSynced(entryId: String) {
        continuation?.yield(.markAsSynced(entryId: entryId))
    }
}