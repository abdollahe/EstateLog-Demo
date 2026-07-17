// ShellViewModel.swift
@Observable
class ShellViewModel {

    // ─── State ───────────────────────────────────────
    // @Observable tracks all properties automatically
    // No MutableStateFlow needed — property changes
    // trigger SwiftUI re-render directly
    var isOnline: Bool = true
    var webViewReady: Bool = false
    var webViewCanGoBack: Bool = false
    var voiceAssistantActive: Bool = false
    var pendingSyncCount: Int = 0
    var pendingDeepLink: DeepLink? = nil
    var snackbarMessage: String? = nil

    // ─── Effects ─────────────────────────────────────
    // Array instead of Channel — iOS equivalent
    // .onChange in ShellView observes this
    var pendingEffects: [ShellEffect] = []

    // ─── Dependencies ────────────────────────────────
    // No DI framework — manual injection
    private let webBridgeRepository: WebBridgeRepository
    private let offlineRepository: OfflineRepository
    private let connectivityRepository: ConnectivityRepository
    private let speechRepository: SpeechRepository

    // ─── Init ────────────────────────────────────────
    init(
        webBridgeRepository: WebBridgeRepository,
        offlineRepository: OfflineRepository,
        connectivityRepository: ConnectivityRepository,
        speechRepository: SpeechRepository
    ) {
        self.webBridgeRepository = webBridgeRepository
        self.offlineRepository = offlineRepository
        self.connectivityRepository = connectivityRepository
        self.speechRepository = speechRepository

        // Start observing connectivity and bridge events
        // Equivalent of init{ observeConnectivity()
        //                      observeBridgeEvents() }
        Task {
            await observeConnectivity()
        }
        Task {
            await observeBridgeEvents()
        }
    }

    // ─── Intent Handler ──────────────────────────────
    // Single entry point — same as Android
    // @MainActor ensures UI updates on main thread
    // Equivalent of viewModelScope.launch(Dispatchers.Main)
    @MainActor
    func handleIntent(_ intent: ShellIntent) {
        switch intent {

        // ── WebView Lifecycle ──
        case .webViewReady:
            webViewReady = true
            emitEffect(.injectConnectivity(isOnline))

            if let deepLink = pendingDeepLink {
                dispatchDeepLink(deepLink)
                pendingDeepLink = nil
            }

            if isOnline {
                Task { await flushPendingOfflineEntries() }
            }

        case .webViewHistoryChanged(let canGoBack):
            webViewCanGoBack = canGoBack

        case .backPressed:
            emitEffect(.webViewGoBack)

        // ── Connectivity ──
        case .connectivityChanged(let online):
            let wasOffline = !isOnline
            isOnline = online

            if webViewReady {
                emitEffect(.injectConnectivity(online))
            }

            if online && wasOffline {
                Task { await flushPendingOfflineEntries() }
            }

        // ── Notifications ──
        case .notificationTapped(let payload):
            let deepLink = DeepLink.from(payload: payload)
            if webViewReady {
                dispatchDeepLink(deepLink)
            } else {
                pendingDeepLink = deepLink
            }

        // ── Voice Assistant ──
        case .voiceFabTapped:
            if voiceAssistantActive {
                voiceAssistantActive = false
                // Mock for demo — same as Android DEBUG build
                emitEffect(.injectVoiceNote(
                    "Buyer very interested in 42 George St — follow up Thursday"
                ))
            } else {
                voiceAssistantActive = true
                // Real implementation would start
                // AVAudioEngine / SFSpeechRecognizer here
            }

        // ── Offline Sync ──
        case .offlineEntrySaveRequested(let fieldId, let value):
            Task {
                await offlineRepository.save(
                    PendingEntry(fieldId: fieldId, value: value)
                )
                await MainActor.run {
                    pendingSyncCount += 1
                }
            }

        case .entrySynced(let entryId):
            Task {
                await offlineRepository.delete(entryId: entryId)
                await MainActor.run {
                    pendingSyncCount -= 1
                }
            }
        }
    }

    // ─── Private Helpers ─────────────────────────────

    private func emitEffect(_ effect: ShellEffect) {
        pendingEffects.append(effect)
    }

    private func dispatchDeepLink(_ deepLink: DeepLink) {
        guard let json = deepLink.toJson() else { return }
        emitEffect(.injectDeepLink(json))
    }

    // Equivalent of observeConnectivity() in Android
    // Uses AsyncStream instead of Flow
    private func observeConnectivity() async {
        for await isOnline in connectivityRepository.connectivityStream {
            await MainActor.run {
                handleIntent(.connectivityChanged(isOnline))
            }
        }
    }

    // Equivalent of observeBridgeEvents() in Android
    private func observeBridgeEvents() async {
        for await event in webBridgeRepository.bridgeEvents {
            await MainActor.run {
                switch event {
                case .bridgeReady:
                    handleIntent(.webViewReady)
                case .saveOfflineEntry(let fieldId, let value):
                    handleIntent(
                        .offlineEntrySaveRequested(
                            fieldId: fieldId,
                            value: value
                        )
                    )
                case .markAsSynced(let entryId):
                    handleIntent(.entrySynced(entryId: entryId))
                }
            }
        }
    }

    // Equivalent of flushPendingOfflineEntries()
    private func flushPendingOfflineEntries() async {
        let pending = await offlineRepository.getPendingEntries()
        guard !pending.isEmpty else { return }

        if let json = try? JSONEncoder()
            .encode(pending)
            .toString() {
            await MainActor.run {
                emitEffect(.pushPendingEntries(json))
            }
        }
    }
}