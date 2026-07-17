
protocol WebBridgeRepository {
    var bridgeEvents: AsyncStream<BridgeEvent> { get }
    func onBridgeReady()
    func onSaveOfflineEntry(fieldId: String, value: String)
    func onMarkAsSynced(entryId: String)
}