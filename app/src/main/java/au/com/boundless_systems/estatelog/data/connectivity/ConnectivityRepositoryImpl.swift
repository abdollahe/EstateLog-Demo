// data/connectivity/ConnectivityRepositoryImpl.swift
import Network
import Foundation

class ConnectivityRepositoryImpl: ConnectivityRepository {

    // NWPathMonitor — equivalent of ConnectivityManager
    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(
        label: "au.com.estatelog.connectivity"
    )
    private var continuation: AsyncStream<Bool>.Continuation?

    // AsyncStream — equivalent of callbackFlow in Kotlin
    // Buffers emissions — equivalent of Channel behaviour
    lazy var connectivityStream: AsyncStream<Bool> = {
        AsyncStream { [weak self] continuation in
            guard let self else { return }

            self.continuation = continuation

            // Emit current state immediately on collection
            // Equivalent of trySend(isCurrentlyOnline())
            continuation.yield(self.isCurrentlyOnline())

            // Monitor path changes
            // Equivalent of NetworkCallback in Android
            self.monitor.pathUpdateHandler = { [weak self] path in
                guard let self else { return }

                let isOnline = path.status == .satisfied

                if !isOnline {
                    // Lost — emit immediately
                    // No debounce — agent needs to know NOW
                    continuation.yield(false)
                } else {
                    // Restored — debounce 2 seconds
                    // Wait for signal to stabilise
                    // Equivalent of flatMapLatest + delay in Kotlin
                    DispatchQueue.main.asyncAfter(
                        deadline: .now() + 2.0
                    ) { [weak self] in
                        guard let self else { return }
                        // Verify still online after delay
                        // Prevents false restoration signals
                        if self.monitor.currentPath.status == .satisfied {
                            continuation.yield(true)
                        }
                    }
                }
            }

            self.monitor.start(queue: self.queue)

            // Cleanup when stream is cancelled
            // Equivalent of awaitClose in callbackFlow
            continuation.onTermination = { [weak self] _ in
                self?.monitor.cancel()
            }
        }
    }()

    // Synchronous current state check
    // Equivalent of isCurrentlyOnline() in Android
    func isCurrentlyOnline() -> Bool {
        monitor.currentPath.status == .satisfied
    }

    deinit {
        monitor.cancel()
        continuation?.finish()
    }
}