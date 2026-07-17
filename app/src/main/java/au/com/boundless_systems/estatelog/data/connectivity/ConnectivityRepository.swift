
protocol ConnectivityRepository {
    var connectivityStream: AsyncStream<Bool> { get }
    func isCurrentlyOnline() -> Bool
}