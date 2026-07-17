# EstateLog — Mobile Architecture & Integration Document

> Prepared as part of technical interview preparation.
> Demonstrates architectural thinking around wrapping an existing web CRM in native Android and iOS shells.

---

## 1. Project Overview

### 1.1 What Is EstateLog?

EstateLog is a lightweight property CRM platform designed to help estate agents manage the high volume of daily interactions with their key stakeholders — buyers, vendors, landlords, and tenants.

It provides agents with a focused tool to:

- Track and manage contacts across the property lifecycle
- Monitor active property listings and their current status
- Log interactions — calls, viewings, notes — against contacts and properties
- Stay on top of daily activity — upcoming viewings, pending follow-ups, recent enquiries

### 1.2 The Problem — The Mobile Gap

EstateLog currently exists as a web-based application. Agents access it via a browser on desktop or laptop while in the office. The gap is in the field.

An estate agent's working day is not desk-bound. They move between property viewings, valuation appointments, site visits, and client meetings. During all of these moments, agents need access to their CRM. A browser-based experience on a mobile device is insufficient for the demands and pace of an agent's day in the field.

**The core tension:** The agent's most important moments — the ones where relationships are built and deals are made — are exactly the moments when the CRM is hardest to use.

### 1.3 The Solution — A Phased Native Mobile Approach

Rather than rebuilding the web application from scratch, EstateLog adopts a phased native shell approach.

**Phase 1 — Native Shell Wrapper**
Wrap the existing web application in a native mobile shell on Android and iOS. The web app continues to own all CRM UI and business logic. The native shell provides a proper mobile app experience and the foundation for native feature integration — delivering mobile presence immediately without rebuilding the web layer.

**Phase 2 — Native Feature Integration**

| Feature | Problem It Solves |
|---|---|
| Offline Handling | Agents lose connectivity in basements, rural properties, and new builds. The app must not go blank. |
| Push Notifications | New portal enquiries are time-critical. Agents in the field need instant alerts even when the app is not open. |

**Phase 3 — AI Voice Assistant (Future Vision)**

The agent's deepest problem in the field is context-switching. When standing in front of a prospective buyer building rapport, the last thing they should be doing is looking at their phone filling in forms.

The AI voice assistant allows the agent to speak naturally — *"log viewing at 42 George Street, buyer was very interested, follow up Thursday"* — and the assistant captures, structures, and saves the interaction automatically. This removes the phone as a barrier between agent and client and repositions it as a silent, intelligent partner.

---

## 2. Web Application Scope

### 2.1 Screens

| Screen | Purpose |
|---|---|
| Dashboard | Today's overview — upcoming viewings, follow-ups due, recent enquiries |
| Contacts | List of all contacts — buyers, vendors, landlords, tenants |
| Contact Detail | A single contact — details, linked properties, interaction history, note logging |
| Properties | List of active property listings with status and key details |

### 2.2 Navigation Flows

```
Dashboard
    ├── → Contacts → Contact Detail → back to Contacts
    └── → Properties → back to Dashboard
```

Navigation is handled client-side within the web app using a simple JS router — no page reloads. The native shell does not manage screen-level navigation within the web layer.

### 2.3 Technology Choice — Vanilla JS

The web app is built in plain HTML/CSS/JavaScript with no framework. This is a deliberate decision — it allows the native shell architecture, bridge contract, MVI pattern, offline outbox, and event flows to be demonstrated without React Native experience being a prerequisite.

**The architecture is identical regardless of what runs in the hosted view.** Swapping to React, Vue, or React Native changes only the integration boundary implementation — nothing in the native shell above it changes. The ViewModel, repositories, bridge contract, and all flow patterns remain identical.

---

## 3. The JavaScript Bridge

### 3.1 What the Bridge Is

A WebView is an embedded browser running inside the native app. The web app inside it is sandboxed — it cannot access Android or iOS platform APIs. The JavaScript bridge is the controlled communication channel that breaks this isolation in a deliberate and minimal way.

### 3.2 Direction of Communication — Intentionally Asymmetric

Analysing each native feature reveals the primary flow is **native pushing into the web app** — not the web app pulling from native:

```
Push Notifications    FCM → Native → bridge → Web app routes to screen
Offline Handling      ConnectivityManager → Native → bridge → Web app adjusts
AI Voice Assistant    Native transcription → bridge → Web app fills field
```

**The web app is a receiver of native events. The native shell is the orchestrator.**

This asymmetry is a deliberate design decision — it keeps the bridge surface minimal and the web app free of platform concerns.

### 3.3 How the Bridge Works

**Native → Web direction** uses `evaluateJavascript` on Android and `evaluateJavaScript` on iOS to call named functions registered on `window` by the web app:

```kotlin
webView.evaluateJavascript("window.onConnectivityChanged(false)", null)
```

**Web → Native direction** differs per platform:

```javascript
// Android — Kotlin object injected into window
window.AndroidBridge.saveOfflineEntry(fieldId, value)

// iOS — WKWebView message handler system
window.webkit.messageHandlers.iOSBridge
    .postMessage({ action: 'saveOfflineEntry', fieldId, value })
```

`bridge.js` abstracts this platform difference — the web app calls a single interface and the file routes to the correct platform underneath.

### 3.4 JS Functions Are Stubs — Real Implementation Is Native

The JavaScript functions in `bridge.js` contain no implementation. They are stubs that delegate to whatever the native shell has injected into `window`. The real work happens in Kotlin on Android and Swift on iOS.

On Android, `addJavascriptInterface` injects the Kotlin `WebBridge` object into `window`:

```kotlin
webView.addJavascriptInterface(webBridge, "AndroidBridge")
```

Methods annotated `@JavascriptInterface` become callable from JS.

### 3.5 Critical Implementation Considerations

> **@JavascriptInterface runs on a background thread**
> Methods annotated with `@JavascriptInterface` are NOT called on the Android main thread. Any code that touches UI or posts to a ViewModel must switch to the main thread explicitly via coroutines.

> **The bridge-ready guard**
> The WebView may not have finished loading its JavaScript when a native event fires. The web app signals readiness by calling `window.AndroidBridge.onBridgeReady()` when its JS has fully initialised. The native shell holds any queued events until this signal is received, then flushes them in order.

> **Keep the bridge surface minimal**
> Every function added to the bridge is a coupling point between two independent codebases. Only add to the bridge what genuinely cannot be done within the web layer.

### 3.6 Swapping WebView for React Native

If the web layer is replaced with React Native, the native shell architecture does not change. The contract principle is identical — native exposes capabilities, web layer calls them. Only the transport mechanism changes:

| Concept | WebView World | React Native World |
|---|---|---|
| View component | WebView | ReactRootView |
| Bridge class | Plain Kotlin + @JavascriptInterface | ReactContextBaseJavaModule + @ReactMethod |
| Native → JS | evaluateJavascript() | RCTDeviceEventEmitter |
| JS → Native | window.AndroidBridge | NativeModules.AndroidBridge |
| Dependency | Android SDK built-in | react-android + hermes-android |

ViewModel, repositories, MVI pattern, Flow patterns — all unchanged.

---

## 4. Android Native Shell Architecture

### 4.1 Architectural Pattern — MVI

The Android native shell follows MVI (Model-View-Intent). MVI is chosen over MVVM because:

- The shell manages multiple concurrent state concerns — connectivity, notification state, voice assistant state, WebView readiness — that benefit from a single explicit state object
- User and system intents are discrete events that map naturally to the Intent model
- Side effects (injecting into WebView, launching notification) are one-shot events that MVI's effect channel handles cleanly

```
User / System Action → Intent → ShellViewModel → State (observed by Compose)
                                               → Effect (one-shot events)
```

### 4.2 MVI Contract

```kotlin
data class ShellState(
    val isOnline: Boolean = true,
    val webViewReady: Boolean = false,
    val webViewCanGoBack: Boolean = false,
    val voiceAssistantActive: Boolean = false,
    val pendingSyncCount: Int = 0,
    val pendingDeepLink: DeepLink? = null  // held if notification arrives before WebView ready
)

sealed class ShellIntent {
    object WebViewReady : ShellIntent()
    data class WebViewHistoryChanged(val canGoBack: Boolean) : ShellIntent()
    object BackPressed : ShellIntent()
    data class ConnectivityChanged(val isOnline: Boolean) : ShellIntent()
    data class NotificationTapped(val payload: NotificationPayload) : ShellIntent()
    object VoiceFabTapped : ShellIntent()
    data class VoiceNoteCompleted(val transcribedText: String) : ShellIntent()
    data class OfflineEntrySaveRequested(val fieldId: String, val value: String) : ShellIntent()
    data class EntrySynced(val entryId: String) : ShellIntent()
}

sealed class ShellEffect {
    object WebViewGoBack : ShellEffect()
    data class InjectConnectivity(val isOnline: Boolean) : ShellEffect()
    data class InjectDeepLink(val deepLinkJson: String) : ShellEffect()
    data class PushPendingEntries(val entriesJson: String) : ShellEffect()
    data class InjectVoiceNote(val text: String) : ShellEffect()
}
```

### 4.3 Screen Structure

```
MainActivity (singleTop)
    └── ShellScreen (Compose)
            ├── EstateLogWebView (AndroidView wrapping WebView)
            ├── ConnectivityBanner (native overlay — web app cannot render this)
            └── VoiceAssistantFAB (stateful FAB)
```

**singleTop launch mode** is critical — prevents a new Activity instance when a notification is tapped while the app is running. Routes to `onNewIntent()` instead of `onCreate()`.

### 4.4 WebView Injection — Architectural Decision

`evaluateJavascript` is a UI operation — it targets a View and must run on the main thread. This means it cannot live in the ViewModel (which must not hold View references — memory leak risk across configuration changes) or in the Repository (UI dependency in a data layer).

The correct pattern mirrors how navigation effects are handled in MVI:

```kotlin
// ViewModel decides WHAT to inject and WHEN — emits Effect
_effect.send(ShellEffect.InjectConnectivity(isOnline))

// Compose holds WebView reference and acts on Effect
LaunchedEffect(Unit) {
    viewModel.effect.collect { effect ->
        when (effect) {
            is ShellEffect.InjectConnectivity ->
                webViewRef.value?.evaluateJavascript(
                    "window.onConnectivityChanged(${effect.isOnline})", null
                )
        }
    }
}
```

**The WebView injection effect is identical in pattern to a navigation effect.** The ViewModel emits it, Compose collects it in `LaunchedEffect`, and the UI layer acts on it. The ViewModel never touches the WebView directly.

### 4.5 Back Press Handling

The WebView maintains its own internal navigation history. Without explicit back press handling, pressing back always exits the app even if the web app has screens to go back to.

```kotlin
override fun onBackPressed() {
    if (viewModel.state.value.webViewCanGoBack) {
        viewModel.handleIntent(ShellIntent.BackPressed)
        // Effect: WebViewGoBack → webView.goBack()
    } else {
        super.onBackPressed()
    }
}
```

`webViewCanGoBack` is kept in sync via `WebViewClient.doUpdateVisitedHistory`.

### 4.6 VoiceAssistantFAB — Stateful Design

The FAB is a pure reflection of `ShellState.voiceAssistantActive`. It has no logic of its own.

```
FAB inactive → agent taps → ShellIntent.VoiceFabTapped
ViewModel starts SpeechRecognizer, sets voiceAssistantActive = true
FAB shows pulsing stop icon

Agent taps again → ShellIntent.VoiceFabTapped
SpeechRecognizer stops, transcription completes
ShellIntent.VoiceNoteCompleted(text) emitted
Effect: InjectVoiceNote → window.onVoiceNoteReady(text)
FAB returns to inactive
```

### 4.7 Notification and Deep Link Flow

Two entry points handle notification taps depending on app state:

```
App killed    → onCreate()   → intent via getIntent()
App running   → onNewIntent() → intent via parameter
                                NOT getIntent() — common bug
```

Both route to the same `handleIncomingIntent()` function.

**The deep link timing problem:** When the app is killed and a notification is tapped, the WebView is not yet loaded when the notification intent arrives. Calling `evaluateJavascript` into an uninitialised WebView results in silent failure.

**Solution — `pendingDeepLink` in state:**

```
NotificationTapped arrives
    │
    ├── webViewReady = true  → dispatch immediately
    │
    └── webViewReady = false → store in ShellState.pendingDeepLink
                               released when WebViewReady intent fires
```

Storing the deep link in `ShellState` rather than a separate queue is correct — it IS state. "There is a pending navigation instruction waiting to be executed" is a state condition, not an event.

### 4.8 Push Notification Simulation — No FCM Required

For local development and demo, notifications are simulated via ADB:

```bash
adb shell am broadcast \
  -a com.estatelog.PUSH_NOTIFICATION \
  --es payload '{"type":"new_enquiry","screen":"contact_detail",
  "contactId":"C-1234","message":"New enquiry from John Smith"}'
```

A `BroadcastReceiver` handles this and exercises the identical code path as FCM — same ViewModel flow, same deep link, same bridge injection.

---

## 5. Repository Architecture

### 5.1 Two Repositories, One Orchestrator

```
WebBridgeRepository         OfflineRepository
───────────────────         ─────────────────
Concern: communication      Concern: persistence
Active — pushes events      Passive — called imperatively
Channel<BridgeEvent>        suspend functions only
No persistence              No bridge knowledge
No Room / DataStore         No Channel / Flow

Both injected into ShellViewModel
ViewModel is the only place that knows about both
Neither repository knows the other exists
```

### 5.2 WebBridgeRepository — Three Scenarios

#### Why `SharedFlow` for Repository-to-ViewModel Communication?

In a reactive hybrid architecture, the Repository acts as the single source of truth for events originating from external, non-Compose environments (e.g., a JavaScript Bridge within a `WebView`). `SharedFlow` is the superior choice for this layer for the following reasons:

- **Multicast Capability (One-to-Many):** Unlike a `Channel`, which is a unicast queue that splits events among competing consumers, `SharedFlow` broadcasts every emitted event to all active subscribers. This allows the repository to remain agnostic of its consumers; whether you have one ViewModel, a logging service, or an analytics tracker, all can observe the same event stream without interfering with one another.
- **Configurable Backpressure:** `SharedFlow` provides a sophisticated buffer management system. Through `extraBufferCapacity` and `onBufferOverflow` strategies, the repository can handle bursts of events from the JavaScript bridge without blocking the bridge thread or crashing the application.
- **Stream vs. Queue:** While `Channel` is excellent for "guaranteed once" delivery of private messages, `SharedFlow` is built for "event streaming." For a bridge interface, events are often transient occurrences that should be broadcasted rather than held in a private, exclusive queue.

#### Mitigating the "Zero-Collector" Failure Scenario

A common critique of `SharedFlow` is the potential for data loss when no collectors are active—a scenario that occurs during the transition between ViewModel lifecycles (destruction and recreation).

We bypass this risk through two architectural guarantees:

- **Singleton Lifetime (DI Scope):** By declaring the Repository as a `single` (Singleton) in the Dependency Injection container (e.g., Koin), the instance of the Repository—and consequently the `SharedFlow` instance it holds—persists for the entire duration of the application process. It is never garbage collected during UI navigation or screen rotation.
- **Decoupled Emission (Application-Scoped Coroutines):** By injecting an `AppScope` (an application-level `CoroutineScope`) into the Repository, we detach event emission from the ephemeral `viewModelScope`. Because the `AppScope` lives as long as the application itself, an emission launched via `appScope.launch` will complete successfully even if the UI is currently being torn down or is not yet initialized.

#### Summary of Operational Flow

1. **Event Production:** The JavaScript Bridge triggers a method in the Repository.
2. **Scope Delegation:** The Repository uses the injected `AppScope` to emit the event. This guarantees the emission is not cancelled by UI lifecycle changes.
3. **Persistence:** Since the Repository is a `Singleton`, the `SharedFlow` buffer remains in memory throughout the application lifecycle.
4. **Consumption:** When a ViewModel is initialized, it subscribes to the `SharedFlow`. Because the Repository is a `Singleton`, the ViewModel immediately receives the current stream of events. If events were buffered during the ViewModel's initialization or recreation, the `extraBufferCapacity` ensures those events are delivered to the ViewModel as soon as the collection starts.

This combination of **Singleton-scoped storage** and **Application-scoped emission** creates a robust, loss-resistant, and decoupled event pipeline, ensuring that the critical bridge communication remains stable regardless of the state of the UI components.

### 5.3 WebBridge — Thin Adapter

`WebBridge.kt` is a pure adapter with zero logic. It receives `@JavascriptInterface` calls on a background thread and immediately delegates to `WebBridgeRepository`. The repository handles threading via `externalScope.launch{}`.

### 5.4 Storage Abstraction — Three Layers

```
OfflineRepository (interface)     ← ViewModel only knows this
    └── OfflineRepositoryImpl     ← owns serialisation logic
            └── LocalStorage (interface)  ← abstracts storage tech
                    └── DataStoreLocalStorage  ← only place DataStore mentioned
```

**Why this abstraction:**
- Testable — `FakeLocalStorage` replaces DataStore in unit tests, no Android context needed
- Swappable — change DataStore to Room, SQLite, or encrypted storage by replacing one class
- Single concern — `OfflineRepository` owns business logic, `LocalStorage` owns persistence mechanics

DataStore is chosen over Room for simplicity — pending entries serialised as a JSON list under a single key. The interface hides this entirely from the ViewModel.

### 5.5 ConnectivityRepository — Asymmetric Debounce

Network connectivity can flicker in field conditions. Without debouncing, multiple sync attempts fire in rapid succession.

**Key decision — debounce only the restored signal, not the lost signal:**

```
Lost signal  → immediate emission
               Agent needs to know NOW before submitting anything
               Offline banner appears instantly
               Field saves route to DataStore immediately

Restored     → debounced 2 seconds
               Wait for signal to stabilise
               Prevents redundant API calls and duplicate submissions
```

`flatMapLatest` provides per-emission control — unlike `debounce()` which applies uniformly to all emissions:

```kotlin
.flatMapLatest { isOnline ->
    if (!isOnline) flowOf(false)                          // immediate
    else flowOf(true).onStart { delay(2000) }             // debounced
}
.distinctUntilChanged()
```

`flatMapLatest` cancels the previous inner flow on each new emission — if signal keeps flickering, the 2-second delay keeps restarting from zero.

`NET_CAPABILITY_VALIDATED` is used in addition to `NET_CAPABILITY_INTERNET` — ensures actual internet access beyond the local network, not just a captive portal connection.

---

## 6. AI Voice Assistant — Design Decision

> **Separation of Input Source from Data Flow**
>
> The AI voice assistant is architected as an alternative input method, not a parallel feature. It is a separate, independently developed module that produces a transcribed string. Once produced, that string is injected into the active web app field via the bridge — and from that point the system treats it identically to text entered via the soft keyboard.
>
> This is an application of separation of concerns and modularisation:
> - Voice module — responsible only for capturing and transcribing speech
> - Bridge contract — responsible only for injecting the result into the web layer
> - Offline handling flow — responsible only for persisting and syncing field values
>
> None of these modules knows about the others. The practical consequence: **if the device is offline when the agent uses the voice assistant, the same offline flow handles persistence and sync automatically — no additional code required in the voice module.**
>
> New input methods (barcode scanning, NFC, photo OCR) can be added in the future and will benefit from offline handling without any changes to the offline infrastructure.

---

## 7. Complete Event Flows

### 7.1 Native → Web: Connectivity Lost and Offline Entry Saved

```
ConnectivityRepository detects network loss (immediate — no debounce)
    ↓
Flow emits false
    ↓
ShellViewModel.observeConnectivity() collects
    ↓
handleIntent(ConnectivityChanged(isOnline = false))
    ↓
ShellState.isOnline = false
Effect: InjectConnectivity(false)
    ↓
ShellScreen LaunchedEffect collects effect
evaluateJavascript("window.onConnectivityChanged(false)")
    ↓
Web app: offline banner shown, AppState.isOnline = false
    ↓
Agent types in note field
FormHandler.onFieldInput() checks AppState.isOnline → false
    ↓
NativeBridge.saveOfflineEntry(fieldId, value) called in JS
    ↓
window.AndroidBridge.saveOfflineEntry() crosses bridge
    ↓
WebBridge.saveOfflineEntry() — background thread
    ↓
WebBridgeRepository.onSaveOfflineEntry() emits to Channel
    ↓
ShellViewModel.observeBridgeEvents() collects BridgeEvent
    ↓
handleIntent(OfflineEntrySaveRequested(fieldId, value))
    ↓
offlineRepository.save(PendingEntry) → DataStore
ShellState.pendingSyncCount++
```

### 7.2 Native → Web: Connectivity Restored and Sync

```
ConnectivityRepository detects restoration
    ↓
flatMapLatest starts 2 second debounce delay
Signal stable for 2 seconds
    ↓
Flow emits true
    ↓
handleIntent(ConnectivityChanged(isOnline = true))
    ↓
ShellState.isOnline = true
flushPendingOfflineEntries() called
    ↓
offlineRepository.getPendingEntries() → List<PendingEntry>
Gson().toJson(entries)
    ↓
Effect: PushPendingEntries(json)
    ↓
If webViewReady:
    evaluateJavascript("window.onSyncPendingData($json)")
    ↓
    Web app SyncManager.sync() iterates entries
    API call per entry (simulated)
    On success: NativeBridge.markAsSynced(entry.id)
        ↓
        WebBridgeRepository → Channel → ViewModel
        handleIntent(EntrySynced(entryId))
        offlineRepository.delete(entryId)
        ShellState.pendingSyncCount--

If not webViewReady:
    Held until WebViewReady intent fires
```

### 7.3 Native → Web: Push Notification Deep Link

```
FCM delivers payload (or ADB simulation)
    ↓
EstateLogFirebaseService.onMessageReceived()
System notification shown natively
    ↓
Agent taps notification
    ↓
App killed → MainActivity.onCreate() → getIntent()
App running → MainActivity.onNewIntent() → intent parameter
    ↓
handleIncomingIntent(intent)
    ↓
handleIntent(NotificationTapped(payload))
    ↓
DeepLink.fromNotificationPayload(payload)
    ↓
webViewReady = true  → dispatchDeepLink() immediately
                        Effect: InjectDeepLink(json)
                        evaluateJavascript("window.onNotificationTapped($json)")
                        Web app Router.navigateFromPayload()
                        Navigates to Contact Detail for C-1234

webViewReady = false → ShellState.pendingDeepLink = deepLink
                        Released when WebViewReady fires
```

### 7.4 Native → Web: Voice Assistant

```
Agent taps FAB (inactive state)
    ↓
handleIntent(VoiceFabTapped)
    ↓
ShellState.voiceAssistantActive = true
FAB shows pulsing stop icon
SpeechRepository.startListening() → callbackFlow
    ↓
Agent speaks naturally
    ↓
Agent taps FAB again
    ↓
handleIntent(VoiceFabTapped)
SpeechRepository.stopListening()
    ↓
SpeechRecognizer.onResults() → Flow emits transcribed text
    ↓
handleIntent(VoiceNoteCompleted(transcribedText))
    ↓
ShellState.voiceAssistantActive = false
Effect: InjectVoiceNote(text)
    ↓
evaluateJavascript("window.onVoiceNoteReady('$text')")
    ↓
Web app: active textarea populated with transcribed text
FormHandler.onFieldInput() triggered
If offline → routes through offline flow automatically
```

### 7.5 Web → Native: Bridge Event Flow

```
JS calls window.AndroidBridge.saveOfflineEntry(fieldId, value)
    ↓
WebBridge.saveOfflineEntry() — background thread (@JavascriptInterface)
    ↓
WebBridgeRepository.onSaveOfflineEntry()
externalScope.launch { _bridgeEvents.send(BridgeEvent.SaveOfflineEntry) }
    ↓
Channel.UNLIMITED buffers event
(safe during ViewModel recreation — no collector needed)
    ↓
ShellViewModel.observeBridgeEvents() collects
    ↓
Converts BridgeEvent → ShellIntent
handleIntent() processes
```

---

## 8. iOS Native Shell Architecture

*[To be completed — SwiftUI shell, WKWebView hosting, bridge via WKScriptMessageHandler, same feature flows mapped to iOS APIs]*

---

## 9. Architectural Decision Log

| Decision | Options Considered | Chosen | Reason |
|---|---|---|---|
| Host pattern | RN-as-host, Native-as-host | Native-as-host | Native owns lifecycle, payments never touch bridge, new screens in Compose |
| Bridge direction | Bidirectional, Native→Web only | Asymmetric Native→Web | Web app already handles its own concerns, native extends perception only |
| Bridge injection point | Repository, ViewModel, Compose | Compose (LaunchedEffect) | evaluateJavascript is a UI operation — must run on main thread with View reference |
| Bridge event transport | StateFlow, SharedFlow, Channel | Channel.UNLIMITED | Only option that buffers during zero-collector gaps (ViewModel recreation) |
| Storage | Room, DataStore | DataStore + LocalStorage interface | Simpler for concept, interface makes it swappable and testable |
| Connectivity debounce | Debounce all, Debounce none, Asymmetric | Asymmetric | Lost = immediate (agent safety), Restored = debounced (prevent redundant sync) |
| Deep link timing | Dispatch immediately, Hold in state | Hold in ShellState.pendingDeepLink | WebView may not be ready — state survives configuration changes |
| DI framework | Hilt, Koin | Koin | Lighter weight, no annotation processing, DSL is readable |
| AI voice input | Separate feature, Input method abstraction | Input method abstraction | Separation of concerns — offline flow handles persistence regardless of input source |
| Notification simulation | FCM only, ADB broadcast | ADB broadcast for dev | Same code path, no backend dependency, works in any environment |

---

*Document in progress — iOS section to be added.*
