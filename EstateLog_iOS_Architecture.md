# EstateLog — iOS Native Shell Architecture

> iOS section of the EstateLog architecture document.
> Maps directly to the Android implementation — add this as Section 8 of the main document.

---

## 8. iOS Native Shell Architecture

### 8.1 Entry Point — Mapping to Android

```
Android                         iOS
────────────────────────        ────────────────────────
AndroidManifest.xml             Info.plist
  permissions, metadata           permissions, metadata
  no code                         no code

class EstateLogApp              @main
  : Application()               struct EstateLogApp: App
  override fun onCreate()         init() { DIContainer setup }
  startKoin { }

class MainActivity              No separate class needed
  : ComponentActivity()         App.body: some Scene
  setContent { ShellScreen() }    WindowGroup { ShellView() }
```

`@main` combines both `Application` class and `MainActivity` into one struct. The `init()` block serves as `Application.onCreate()`. The `body` property serves as `setContent {}`.

```swift
// EstateLogApp.swift
@main
struct EstateLogApp: App {

    init() {
        // Equivalent of startKoin { modules(appModule) }
        // Triggers lazy DIContainer initialisation
        _ = DIContainer.shared
    }

    var body: some Scene {
        WindowGroup {
            ShellView()  // equivalent of ShellScreen()
        }
    }
}
```

---

### 8.2 Why Structs — Value Types vs Reference Types

SwiftUI views are **structs** — value types allocated on the stack. This is a deliberate design decision mirroring Compose's function-based approach:

```
Android Compose                 iOS SwiftUI
────────────────────────        ────────────────────────
@Composable functions           View protocol structs
  recreated on recomposition      recreated on re-evaluation
  no identity — just functions    no identity — just values
  fast, no heap allocation        fast, stack allocated

ViewModel (class)               @Observable class
  heap allocated                  heap allocated
  stable identity                 stable identity
  survives recomposition          survives via @State
```

The `some` keyword in `var body: some Scene` is an **opaque return type** — the compiler infers the concrete type, the caller only sees the protocol constraint. Equivalent to Kotlin's type inference (`val x = ...`) but applied to return types specifically. It exists because Swift protocols with `associatedtype` cannot be used as plain return types.

---

### 8.3 Protocol vs Interface

Swift `protocol` = Kotlin `interface`. They are conceptually identical:

```swift
// Swift
protocol OfflineRepository {
    func save(entry: PendingEntry) async
    func getPendingEntries() async -> [PendingEntry]
}

class OfflineRepositoryImpl: OfflineRepository {
    func save(entry: PendingEntry) async { ... }
    func getPendingEntries() async -> [PendingEntry] { ... }
}
```

```kotlin
// Kotlin equivalent
interface OfflineRepository {
    suspend fun save(entry: PendingEntry)
    suspend fun getPendingEntries(): List<PendingEntry>
}

class OfflineRepositoryImpl : OfflineRepository {
    override suspend fun save(entry: PendingEntry) { ... }
    override suspend fun getPendingEntries() = ...
}
```

Key difference: Swift protocols can have `associatedtype` requirements which Kotlin handles via generics. `NSObject` inheritance is required when conforming to UIKit/Objective-C protocols — a legacy requirement with no Android equivalent.

---

### 8.4 The UIViewRepresentable Pattern — AndroidView Equivalent

`UIViewRepresentable` is the iOS equivalent of `AndroidView` — it bridges SwiftUI's declarative world and UIKit's imperative view system:

```
Android                         iOS
────────────────────────        ────────────────────────
AndroidView {}                  UIViewRepresentable
  factory lambda                  makeUIView()
    called once                     called once
    creates View                    creates UIView

  update lambda                   updateUIView()
    called on recomposition         called on state change
    updates existing View           updates existing UIView
```

```swift
struct EstateLogWebView: UIViewRepresentable {

    var webBridgeRepository: WebBridgeRepository
    var onWebViewCreated: (WKWebView) -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(webBridgeRepository: webBridgeRepository)
    }

    func makeUIView(context: Context) -> WKWebView {
        let contentController = WKUserContentController()
        contentController.add(context.coordinator, name: "iOSBridge")

        let config = WKWebViewConfiguration()
        config.userContentController = contentController

        let webView = WKWebView(frame: .zero, configuration: config)
        webView.navigationDelegate = context.coordinator

        if let url = Bundle.main.url(
            forResource: "index", withExtension: "html"
        ) {
            webView.loadFileURL(
                url,
                allowingReadAccessTo: url.deletingLastPathComponent()
            )
        }

        onWebViewCreated(webView)
        return webView
    }

    func updateUIView(_ webView: WKWebView, context: Context) {
        // Empty — effects handled at ShellView level via .onChange
        // Equivalent of empty update lambda in AndroidView
    }
}
```

---

### 8.5 The Coordinator Pattern

The Coordinator is the most iOS-specific concept. It exists because:

**The problem:** SwiftUI view structs are value types — recreated freely as SwiftUI re-evaluates the hierarchy. UIKit components like `WKWebView` need stable delegate objects that persist and receive callbacks over time. A struct cannot be a delegate target — its memory address is not stable.

**The solution:** The Coordinator is a **class** (reference type, heap allocated) that SwiftUI creates once and keeps alive for the `UIViewRepresentable`'s lifetime. UIKit stores a pointer to it as the delegate. When callbacks fire, they reach a stable object.

```
Android equivalent
────────────────────────────────────────────────────────
The factory lambda in AndroidView runs once.
Anonymous object listeners created inside it are stable
heap-allocated reference types — no special pattern needed.

Kotlin's object expressions naturally produce stable heap
instances. Swift requires explicit class declaration.
Hence the Coordinator became a named pattern on iOS.
```

The Coordinator combines two Android responsibilities:

```
Android                         iOS Coordinator
────────────────────────        ────────────────────────
WebBridge.kt                    WKScriptMessageHandler
  @JavascriptInterface            userContentController()
  receives JS → Native calls      receives JS → Native calls
  delegates to repository         delegates to repository

WebViewClient                   WKNavigationDelegate
  object : WebViewClient()        didFinish navigation
  intercepts page events          didCommit navigation
  delegates to ViewModel          delegates to repository
```

```swift
// bridge/Coordinator.swift
import WebKit

class Coordinator: NSObject,
    WKNavigationDelegate,
    WKScriptMessageHandler {

    private let webBridgeRepository: WebBridgeRepository

    init(webBridgeRepository: WebBridgeRepository) {
        self.webBridgeRepository = webBridgeRepository
    }

    // WKNavigationDelegate — equivalent of WebViewClient

    func webView(_ webView: WKWebView,
        didFinish navigation: WKNavigation!) {
        print("[EstateLog] WebView page finished loading")
    }

    func webView(_ webView: WKWebView,
        didFail navigation: WKNavigation!,
        withError error: Error) {
        print("[EstateLog] Navigation failed: \(error)")
    }

    func webView(_ webView: WKWebView,
        didFailProvisionalNavigation navigation: WKNavigation!,
        withError error: Error) {
        print("[EstateLog] Provisional navigation failed: \(error)")
    }

    func webView(_ webView: WKWebView,
        didCommit navigation: WKNavigation!) {
        // Track back stack — equivalent of doUpdateVisitedHistory()
        webBridgeRepository.onWebViewHistoryChanged(
            canGoBack: webView.canGoBack
        )
    }

    // WKScriptMessageHandler — equivalent of @JavascriptInterface
    // Called when JS calls:
    // window.webkit.messageHandlers.iOSBridge.postMessage({...})
    //
    // Key difference from Android:
    // Android @JavascriptInterface fires on background thread
    // iOS WKScriptMessageHandler fires on main thread

    func userContentController(
        _ userContentController: WKUserContentController,
        didReceive message: WKScriptMessage
    ) {
        guard let body = message.body as? [String: Any],
              let action = body["action"] as? String
        else {
            print("[EstateLog] Invalid bridge message")
            return
        }

        print("[EstateLog] Bridge action: \(action)")

        switch action {
        case "onBridgeReady":
            webBridgeRepository.onBridgeReady()

        case "saveOfflineEntry":
            guard let fieldId = body["fieldId"] as? String,
                  let value = body["value"] as? String
            else { return }
            webBridgeRepository.onSaveOfflineEntry(
                fieldId: fieldId, value: value
            )

        case "markAsSynced":
            guard let entryId = body["entryId"] as? String
            else { return }
            webBridgeRepository.onMarkAsSynced(entryId: entryId)

        default:
            print("[EstateLog] Unknown action: \(action)")
        }
    }
}
```

---

### 8.6 @Observable — The ViewModel Equivalent

`@Observable` is a Swift macro that makes a plain class observable by SwiftUI — equivalent of inheriting from `ViewModel` on Android:

```
Android                         iOS
────────────────────────        ────────────────────────
class ShellViewModel            @Observable
  : ViewModel()                 class ShellViewModel

MutableStateFlow<State>         @Observable properties
  one state object                individual properties
  explicit collect                SwiftUI reads directly

StateFlow.collectAsState()      automatic — @Observable
  explicit subscription           tracks property access

viewModelScope                  Task {}
  structured coroutine scope      Swift concurrency

Dispatchers.Main                @MainActor
Dispatchers.IO                  Task {} off main actor

suspend fun                     async func

Flow<T>                         AsyncStream<T>
  .collect {}                     for await x in stream {}

Channel<Effect>                 var pendingEffects: [ShellEffect]
  LaunchedEffect collects         .onChange observes
```

Key lifecycle difference:

```
Android ViewModel               iOS @Observable
────────────────────────        ────────────────────────
Survives rotation               Does NOT survive
  automatically                   view recreation
  framework managed               unless held in @State

@State private var viewModel    keeps instance alive
  = ShellViewModel(...)           across re-evaluations
```

---

### 8.7 MVI on iOS

MVI maps directly — `sealed class` becomes `enum` with associated values:

```swift
// ShellIntent.swift
enum ShellIntent {
    case webViewReady
    case webViewHistoryChanged(canGoBack: Bool)
    case backPressed
    case connectivityChanged(Bool)
    case notificationTapped(NotificationPayload)
    case voiceFabTapped
    case offlineEntrySaveRequested(fieldId: String, value: String)
    case entrySynced(entryId: String)
}

// ShellEffect.swift
enum ShellEffect {
    case webViewGoBack
    case injectConnectivity(Bool)
    case injectDeepLink(String)
    case injectNotificationPayload(String)
    case pushPendingEntries(String)
    case injectVoiceNote(String)
    case showSnackbar(String)
}
```

```
Kotlin sealed class             Swift enum with associated values
────────────────────────        ────────────────────────
sealed class ShellIntent        enum ShellIntent
data class ConnectivityChanged  case connectivityChanged(Bool)
  (val isOnline: Boolean)
object WebViewReady             case webViewReady
when (intent) { }              switch intent { }
  exhaustive — compiler           exhaustive — compiler
  enforces all cases              enforces all cases
```

---

### 8.8 Effect Handling — .onChange vs LaunchedEffect

On Android effects travel through a `Channel` collected by `LaunchedEffect`. iOS has no equivalent coroutine mechanism — effects travel through `@Observable` array state observed by `.onChange`:

```
Android                         iOS
────────────────────────        ────────────────────────
Channel<ShellEffect>            var pendingEffects: [ShellEffect]
  buffers effects                 array queues effects

LaunchedEffect(Unit) {          .onChange(of: viewModel
  viewModel.effect                .pendingEffects) { _, effects in
    .collect { effect in           effects.forEach {
      handleEffect(effect)           handleEffect($0)
    }                              }
}                               }

handleEffect() in               handleEffect() in
  ShellScreen                     ShellView
  has webViewRef                  has webViewRef

webViewRef in remember {}       @State var webViewRef: WKWebView?
```

---

### 8.9 ShellView — The SwiftUI Shell

```swift
// ui/shell/ShellView.swift
import SwiftUI
import WebKit

struct ShellView: View {

    @State private var viewModel = ShellViewModel(
        webBridgeRepository: DIContainer.shared.webBridgeRepository,
        offlineRepository: DIContainer.shared.offlineRepository,
        connectivityRepository: DIContainer.shared.connectivityRepository,
        speechRepository: DIContainer.shared.speechRepository
    )

    @State private var webViewRef: WKWebView? = nil

    var body: some View {
        ZStack {
            // WebView host — equivalent of AndroidView
            EstateLogWebView(
                webBridgeRepository:
                    DIContainer.shared.webBridgeRepository,
                onWebViewCreated: { webView in
                    webViewRef = webView
                }
            )
            .ignoresSafeArea()

            // Connectivity banner — native overlay
            // equivalent of ConnectivityBanner in Compose
            VStack {
                if !viewModel.isOnline {
                    ConnectivityBanner()
                }
                Spacer()
            }

            // Voice assistant FAB — bottom right
            // equivalent of VoiceAssistantFAB in Compose
            VStack {
                Spacer()
                HStack {
                    Spacer()
                    VoiceAssistantFAB(
                        isActive: viewModel.voiceAssistantActive,
                        onTap: {
                            viewModel.handleIntent(.voiceFabTapped)
                        }
                    )
                    .padding(16)
                }
            }
        }
        // Effect handling — equivalent of LaunchedEffect in Compose
        .onChange(of: viewModel.pendingEffects) { _, effects in
            guard !effects.isEmpty else { return }
            viewModel.pendingEffects = []
            effects.forEach { handleEffect($0) }
        }
    }

    // Equivalent of LaunchedEffect collect block in ShellScreen
    private func handleEffect(_ effect: ShellEffect) {
        switch effect {
        case .injectConnectivity(let isOnline):
            webViewRef?.evaluateJavaScript(
                "window.onConnectivityChanged(\(isOnline))"
            )
        case .pushPendingEntries(let json):
            webViewRef?.evaluateJavaScript(
                "window.onSyncPendingData(\(json))"
            )
        case .injectVoiceNote(let text):
            webViewRef?.evaluateJavaScript(
                "window.onVoiceNoteReady('\(text)')"
            )
        case .injectDeepLink(let json):
            webViewRef?.evaluateJavaScript(
                "window.onNotificationTapped(\(json))"
            )
        case .injectNotificationPayload(let json):
            webViewRef?.evaluateJavaScript(
                "window.onNotificationReceived(\(json))"
            )
        case .webViewGoBack:
            webViewRef?.goBack()
        case .showSnackbar(let message):
            viewModel.snackbarMessage = message
        }
    }
}
```

---

### 8.10 ShellViewModel

```swift
// ui/shell/ShellViewModel.swift
import Foundation

@Observable
class ShellViewModel {

    // ─── State ───────────────────────────────────────
    // No MutableStateFlow needed
    // @Observable tracks all properties automatically
    var isOnline: Bool = true
    var webViewReady: Bool = false
    var webViewCanGoBack: Bool = false
    var voiceAssistantActive: Bool = false
    var pendingSyncCount: Int = 0
    var pendingDeepLink: DeepLink? = nil
    var snackbarMessage: String? = nil

    // ─── Effects ─────────────────────────────────────
    // Array instead of Channel
    // .onChange in ShellView observes this
    var pendingEffects: [ShellEffect] = []

    // ─── Dependencies ────────────────────────────────
    private let webBridgeRepository: WebBridgeRepository
    private let offlineRepository: OfflineRepository
    private let connectivityRepository: ConnectivityRepository
    private let speechRepository: SpeechRepository

    // ─── Active Tasks ────────────────────────────────
    // Equivalent of viewModelScope — held to allow cancellation
    private var connectivityTask: Task<Void, Never>?
    private var bridgeTask: Task<Void, Never>?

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

        // Start observing — equivalent of init { } in Android VM
        connectivityTask = Task { await observeConnectivity() }
        bridgeTask = Task { await observeBridgeEvents() }
    }

    deinit {
        // Cancel tasks on deallocation
        // Equivalent of viewModelScope auto-cancellation
        connectivityTask?.cancel()
        bridgeTask?.cancel()
    }

    // ─── Intent Handler ──────────────────────────────
    // Single entry point — same as Android
    @MainActor
    func handleIntent(_ intent: ShellIntent) {
        switch intent {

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

        case .connectivityChanged(let online):
            let wasOffline = !isOnline
            isOnline = online
            if webViewReady {
                emitEffect(.injectConnectivity(online))
            }
            if online && wasOffline {
                Task { await flushPendingOfflineEntries() }
            }

        case .notificationTapped(let payload):
            let deepLink = DeepLink.from(payload: payload)
            if webViewReady {
                dispatchDeepLink(deepLink)
            } else {
                pendingDeepLink = deepLink
            }

        case .voiceFabTapped:
            if voiceAssistantActive {
                // Stop — emit mock result for demo
                voiceAssistantActive = false
                emitEffect(.injectVoiceNote(
                    "Buyer very interested in 42 George St — follow up Thursday"
                ))
            } else {
                voiceAssistantActive = true
                // Real: start SFSpeechRecognizer here
            }

        case .offlineEntrySaveRequested(let fieldId, let value):
            Task {
                await offlineRepository.save(
                    PendingEntry(fieldId: fieldId, value: value)
                )
                await MainActor.run { pendingSyncCount += 1 }
            }

        case .entrySynced(let entryId):
            Task {
                await offlineRepository.delete(entryId: entryId)
                await MainActor.run { pendingSyncCount -= 1 }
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
                    handleIntent(.offlineEntrySaveRequested(
                        fieldId: fieldId, value: value
                    ))
                case .markAsSynced(let entryId):
                    handleIntent(.entrySynced(entryId: entryId))
                case .webViewHistoryChanged(let canGoBack):
                    handleIntent(.webViewHistoryChanged(
                        canGoBack: canGoBack
                    ))
                }
            }
        }
    }

    // Equivalent of flushPendingOfflineEntries() in Android
    private func flushPendingOfflineEntries() async {
        let pending = await offlineRepository.getPendingEntries()
        guard !pending.isEmpty else { return }
        guard let data = try? JSONEncoder().encode(pending),
              let json = String(data: data, encoding: .utf8)
        else { return }
        await MainActor.run {
            emitEffect(.pushPendingEntries(json))
        }
    }
}
```

---

### 8.11 Repository Architecture

#### WebBridgeRepository

```swift
// bridge/BridgeEvent.swift
enum BridgeEvent {
    case bridgeReady
    case saveOfflineEntry(fieldId: String, value: String)
    case markAsSynced(entryId: String)
    case webViewHistoryChanged(canGoBack: Bool)
}

// bridge/WebBridgeRepository.swift
protocol WebBridgeRepository {
    var bridgeEvents: AsyncStream<BridgeEvent> { get }
    func onBridgeReady()
    func onSaveOfflineEntry(fieldId: String, value: String)
    func onMarkAsSynced(entryId: String)
    func onWebViewHistoryChanged(canGoBack: Bool)
}

// bridge/WebBridgeRepositoryImpl.swift
class WebBridgeRepositoryImpl: WebBridgeRepository {

    private var continuation: AsyncStream<BridgeEvent>.Continuation?

    // AsyncStream — equivalent of Channel.UNLIMITED in Kotlin
    // Buffers events when no consumer
    // Same guarantee as Channel during ViewModel recreation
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

    func onWebViewHistoryChanged(canGoBack: Bool) {
        continuation?.yield(
            .webViewHistoryChanged(canGoBack: canGoBack)
        )
    }
}
```

#### OfflineRepository

```swift
// model/PendingEntry.swift
struct PendingEntry: Codable, Identifiable {
    let id: String
    let fieldId: String
    let value: String
    let timestamp: TimeInterval
    let contactId: String?

    init(
        id: String = UUID().uuidString,
        fieldId: String,
        value: String,
        timestamp: TimeInterval = Date().timeIntervalSince1970,
        contactId: String? = nil
    ) {
        self.id = id
        self.fieldId = fieldId
        self.value = value
        self.timestamp = timestamp
        self.contactId = contactId
    }
}

// data/storage/LocalStorage.swift
protocol LocalStorage {
    func putString(key: String, value: String)
    func getString(key: String) -> String?
    func remove(key: String)
    func clear()
}

// data/storage/UserDefaultsLocalStorage.swift
class UserDefaultsLocalStorage: LocalStorage {
    private let defaults = UserDefaults.standard

    func putString(key: String, value: String) {
        defaults.set(value, forKey: key)
    }
    func getString(key: String) -> String? {
        defaults.string(forKey: key)
    }
    func remove(key: String) {
        defaults.removeObject(forKey: key)
    }
    func clear() {
        defaults.removeObject(forKey: "pending_entries")
    }
}

// data/offline/OfflineRepository.swift
protocol OfflineRepository {
    func save(entry: PendingEntry) async
    func getPendingEntries() async -> [PendingEntry]
    func delete(entryId: String) async
    func clear() async
}

// data/offline/OfflineRepositoryImpl.swift
class OfflineRepositoryImpl: OfflineRepository {

    private let storage: LocalStorage
    private let key = "pending_entries"

    init(storage: LocalStorage) {
        self.storage = storage
    }

    func save(entry: PendingEntry) async {
        var current = await getPendingEntries()
        current.append(entry)
        persist(current)
    }

    func getPendingEntries() async -> [PendingEntry] {
        guard let json = storage.getString(key: key),
              let data = json.data(using: .utf8),
              let entries = try? JSONDecoder().decode(
                  [PendingEntry].self, from: data)
        else { return [] }
        return entries
    }

    func delete(entryId: String) async {
        var current = await getPendingEntries()
        current.removeAll { $0.id == entryId }
        persist(current)
    }

    func clear() async {
        storage.remove(key: key)
    }

    private func persist(_ entries: [PendingEntry]) {
        guard let data = try? JSONEncoder().encode(entries),
              let json = String(data: data, encoding: .utf8)
        else { return }
        storage.putString(key: key, value: json)
    }
}
```

#### ConnectivityRepository

```swift
// data/connectivity/ConnectivityRepository.swift
protocol ConnectivityRepository {
    var connectivityStream: AsyncStream<Bool> { get }
    func isCurrentlyOnline() -> Bool
}

// data/connectivity/ConnectivityRepositoryImpl.swift
import Network

class ConnectivityRepositoryImpl: ConnectivityRepository {

    private let monitor = NWPathMonitor()
    private let queue = DispatchQueue(
        label: "au.com.estatelog.connectivity"
    )
    private var continuation: AsyncStream<Bool>.Continuation?

    // AsyncStream — equivalent of callbackFlow in Kotlin
    lazy var connectivityStream: AsyncStream<Bool> = {
        AsyncStream { [weak self] continuation in
            guard let self else { return }
            self.continuation = continuation

            // Emit current state immediately
            // Equivalent of trySend(isCurrentlyOnline())
            continuation.yield(self.isCurrentlyOnline())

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
                    // Equivalent of flatMapLatest + delay in Kotlin
                    DispatchQueue.main.asyncAfter(
                        deadline: .now() + 2.0
                    ) { [weak self] in
                        guard let self else { return }
                        if self.monitor.currentPath.status == .satisfied {
                            continuation.yield(true)
                        }
                    }
                }
            }

            self.monitor.start(queue: self.queue)

            // Equivalent of awaitClose in callbackFlow
            continuation.onTermination = { [weak self] _ in
                self?.monitor.cancel()
            }
        }
    }()

    func isCurrentlyOnline() -> Bool {
        monitor.currentPath.status == .satisfied
    }

    deinit {
        monitor.cancel()
        continuation?.finish()
    }
}
```

---

### 8.12 Dependency Injection — DIContainer

No standard DI framework on iOS. Simple **Singleton service locator** — equivalent of Koin's module:

```swift
// di/DIContainer.swift
class DIContainer {

    // Singleton — equivalent of Koin single{}
    // static let is lazy + thread safe by Swift runtime
    static let shared = DIContainer()
    private init() {}

    // lazy var — created once on first access
    // Equivalent of Koin's single { } lazy evaluation
    // CRITICAL: both Coordinator and ShellViewModel must
    // receive the SAME instance — otherwise events emitted
    // into one AsyncStream, ViewModel listens on another

    lazy var localStorage: LocalStorage = {
        UserDefaultsLocalStorage()
    }()

    lazy var offlineRepository: OfflineRepository = {
        OfflineRepositoryImpl(storage: localStorage)
    }()

    lazy var webBridgeRepository: WebBridgeRepository = {
        WebBridgeRepositoryImpl()
    }()

    lazy var connectivityRepository: ConnectivityRepository = {
        ConnectivityRepositoryImpl()
    }()

    lazy var speechRepository: SpeechRepository = {
        SpeechRepositoryImpl()
    }()
}
```

---

### 8.13 Complete iOS File Structure

```
EstateLog/
    ├── EstateLogApp.swift
    │
    ├── ui/
    │   ├── shell/
    │   │   ├── ShellView.swift
    │   │   ├── ShellViewModel.swift
    │   │   ├── ShellIntent.swift
    │   │   └── ShellEffect.swift
    │   └── components/
    │       ├── ConnectivityBanner.swift
    │       ├── VoiceAssistantFAB.swift
    │       └── EstateLogWebView.swift
    │
    ├── bridge/
    │   ├── Coordinator.swift
    │   ├── WebBridgeRepository.swift
    │   ├── WebBridgeRepositoryImpl.swift
    │   └── BridgeEvent.swift
    │
    ├── data/
    │   ├── storage/
    │   │   ├── LocalStorage.swift
    │   │   └── UserDefaultsLocalStorage.swift
    │   ├── offline/
    │   │   ├── OfflineRepository.swift
    │   │   └── OfflineRepositoryImpl.swift
    │   ├── connectivity/
    │   │   ├── ConnectivityRepository.swift
    │   │   └── ConnectivityRepositoryImpl.swift
    │   └── speech/
    │       ├── SpeechRepository.swift
    │       └── SpeechRepositoryImpl.swift
    │
    ├── model/
    │   ├── PendingEntry.swift
    │   ├── DeepLink.swift
    │   └── NotificationPayload.swift
    │
    └── di/
        └── DIContainer.swift

assets/ (shared with Android)
    ├── index.html
    ├── style.css
    ├── bridge.js
    └── app.js
```

---

### 8.14 Key Android → iOS Mapping Summary

| Concept | Android | iOS |
|---|---|---|
| Entry point | Application + MainActivity | @main App struct |
| Config file | AndroidManifest.xml | Info.plist |
| UI framework | Jetpack Compose | SwiftUI |
| View unit | @Composable function | View protocol struct |
| Layout stack | Box | ZStack |
| Layout column | Column | VStack |
| Layout row | Row | HStack |
| Legacy view bridge | AndroidView | UIViewRepresentable |
| Legacy view host | WebView | WKWebView |
| Bridge factory | factory lambda | makeUIView() |
| Bridge update | update lambda | updateUIView() |
| Stable delegate | anonymous object in factory | Coordinator class |
| JS → Native | @JavascriptInterface | WKScriptMessageHandler |
| Native → JS | evaluateJavascript() | evaluateJavaScript() |
| JS bridge setup | addJavascriptInterface() | WKUserContentController.add() |
| JS call syntax | window.AndroidBridge.method() | window.webkit.messageHandlers.iOSBridge.postMessage() |
| ViewModel | class : ViewModel() | @Observable class |
| State | MutableStateFlow | @Observable properties |
| Effects | Channel<Effect> | var pendingEffects: [Effect] |
| Effect collection | LaunchedEffect + collect | .onChange(of:) |
| Coroutine scope | viewModelScope | Task {} + deinit cancel |
| Main thread | Dispatchers.Main | @MainActor |
| Background thread | Dispatchers.IO | Task {} default |
| Suspend function | suspend fun | async func |
| Reactive stream | Flow<T> | AsyncStream<T> |
| Stream builder | callbackFlow {} | AsyncStream {} |
| Stream emit | trySend() / emit() | continuation.yield() |
| Stream cleanup | awaitClose {} | continuation.onTermination |
| Sealed class | sealed class | enum with associated values |
| Interface | interface | protocol |
| DI framework | Koin | DIContainer (service locator) |
| Singleton | object / single{} | static let shared |
| JSON serialise | Gson().toJson() | JSONEncoder().encode() |
| JSON deserialise | Gson().fromJson() | JSONDecoder().decode() |
| Local storage | DataStore<Preferences> | UserDefaults |
| Network monitor | ConnectivityManager | NWPathMonitor |
| Network callback | NetworkCallback | pathUpdateHandler closure |
| Memory safety | GC | ARC + weak references |
| Retain cycle | not applicable | weak var breaks cycle |
