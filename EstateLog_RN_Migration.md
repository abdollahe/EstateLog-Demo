# EstateLog — Vanilla JS to React Native Migration Guide

> Documents what changes and what stays the same when migrating
> the hosted web layer from vanilla JS/WebView to React Native.

---

## The Core Principle

**The native shell architecture does not change.**

The ViewModel, repositories, MVI pattern, Flow/AsyncStream,
DI container, and all architectural decisions remain identical.
The migration affects only the integration boundary —
the layer between the native shell and the hosted view technology.

```
What changes:           The hosted view layer and its boundary
What stays the same:    Everything above the boundary
```

---

## 1. The Architecture Shift

### Current — Vanilla JS in WebView

```
Native Shell (Android / iOS)
        │
        │ hosts
        ▼
WebView
  └── index.html + bridge.js + app.js
        │
        │ JS calls window.AndroidBridge / window.webkit...
        │ Native calls evaluateJavascript / evaluateJavaScript
        ▼
bridge.js contract
```

### After Migration — React Native

```
Native Shell (Android / iOS)
        │
        │ hosts
        ▼
ReactRootView (Android) / RCTRootView (iOS)
  └── React Native JS bundle (index.android.bundle)
        │
        │ JS calls NativeModules.EstateLogBridge
        │ Native calls DeviceEventEmitter / RCTEventEmitter
        ▼
NativeModule contract
```

The contract principle is identical — native exposes capabilities,
JS layer calls them. Only the transport mechanism changes.

---

## 2. What Changes on Android

### 2.1 Dependencies

```kotlin
// Remove — no longer needed
// WebView is built into Android SDK

// Add — React Native runtime
dependencies {
    implementation("com.facebook.react:react-android:0.73.x")
    implementation("com.facebook.react:hermes-android:0.73.x")
}
```

Also add to `build.gradle` (project level):
```kotlin
// Metro bundler Gradle plugin
plugins {
    id("com.facebook.react") apply false
}
```

### 2.2 View Component

```kotlin
// REMOVE — WebView hosting
AndroidView(
    factory = { context ->
        WebView(context).apply {
            addJavascriptInterface(webBridge, "AndroidBridge")
            loadUrl("file:///android_asset/index.html")
        }
    }
)

// REPLACE WITH — ReactRootView hosting
AndroidView(
    factory = { context ->
        ReactRootView(context).apply {
            startReactApplication(
                reactInstanceManager,
                "EstateLog",   // AppRegistry.registerComponent name
                null           // initialProps if needed
            )
        }
    }
)
```

### 2.3 ReactInstanceManager — Application Level

```kotlin
// EstateLogApp.kt — replaces WebView setup
// ReactInstanceManager is the equivalent of
// having the WebView ready — boots the JS engine once

class EstateLogApp : Application(), ReactApplication {

    private val reactNativeHost = object : DefaultReactNativeHost(this) {
        override fun getPackages() = listOf(
            MainReactPackage(),
            EstateLogBridgePackage()  // our NativeModule package
        )
        override fun getJSMainModuleName() = "index"
        override fun getUseDeveloperSupport() = BuildConfig.DEBUG
    }

    val reactInstanceManager: ReactInstanceManager
        get() = reactNativeHost.reactInstanceManager

    override fun getReactNativeHost() = reactNativeHost
}
```

### 2.4 WebBridge → NativeModule

```kotlin
// REMOVE — WebBridge.kt
// @JavascriptInterface methods on a plain Kotlin class

// REPLACE WITH — NativeModule
class EstateLogBridgeModule(
    reactContext: ReactApplicationContext
) : ReactContextBaseJavaModule(reactContext) {

    // Module name — JS accesses via NativeModules.EstateLogBridge
    override fun getName() = "EstateLogBridge"

    // Equivalent of @JavascriptInterface fun onBridgeReady()
    @ReactMethod
    fun onBridgeReady() {
        webBridgeRepository.onBridgeReady()
    }

    // Equivalent of @JavascriptInterface fun saveOfflineEntry()
    @ReactMethod
    fun saveOfflineEntry(fieldId: String, value: String) {
        webBridgeRepository.onSaveOfflineEntry(fieldId, value)
    }

    // Equivalent of @JavascriptInterface fun markAsSynced()
    @ReactMethod
    fun markAsSynced(entryId: String) {
        webBridgeRepository.onMarkAsSynced(entryId)
    }
}

// Register the module in a ReactPackage
class EstateLogBridgePackage : ReactPackage {
    override fun createNativeModules(
        reactContext: ReactApplicationContext
    ) = listOf(EstateLogBridgeModule(reactContext))

    override fun createViewManagers(
        reactContext: ReactApplicationContext
    ) = emptyList<ViewManager<*, *>>()
}
```

### 2.5 Native → JS Direction

```kotlin
// REMOVE — evaluateJavascript
webViewRef.value?.evaluateJavascript(
    "window.onConnectivityChanged(false)", null
)

// REPLACE WITH — DeviceEventEmitter
// Called from ShellScreen LaunchedEffect — same location
reactContext
    .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
    .emit("onConnectivityChanged", false)
```

### 2.6 ShellViewModel — No Change

```kotlin
// ShellViewModel.kt — UNCHANGED
// ViewModel never knew about WebView or ReactRootView
// It only emits ShellEffect — the UI layer handles the rest

// ShellEffect.InjectConnectivity still emitted the same way
// Only the handler in ShellScreen changes
```

### 2.7 ShellScreen Effect Handler

```kotlin
// REMOVE — WebView injection
is ShellEffect.InjectConnectivity -> {
    webViewRef.value?.evaluateJavascript(
        "window.onConnectivityChanged(${effect.isOnline})", null
    )
}

// REPLACE WITH — RN event emission
is ShellEffect.InjectConnectivity -> {
    reactContext
        .getJSModule(RCTDeviceEventEmitter::class.java)
        .emit("onConnectivityChanged", effect.isOnline)
}
```

### 2.8 Bundle Placement

```bash
# Build the RN JS bundle — replaces static HTML/JS files
react-native bundle \
  --platform android \
  --dev false \
  --entry-file index.js \
  --bundle-output android/app/src/main/assets/index.android.bundle \
  --assets-dest android/app/src/main/res/
```

```
# REMOVE from assets/
assets/index.html
assets/style.css
assets/bridge.js
assets/app.js

# ADD to assets/
assets/index.android.bundle   ← entire RN JS bundle
```

---

## 3. What Changes on iOS

### 3.1 Dependencies

```ruby
# Podfile — add React Native pods
# No equivalent on vanilla JS — WebView is built-in

pod 'React-Core', :path => '../node_modules/react-native/'
pod 'React-RCTNetwork', :path => '../node_modules/react-native/'
pod 'React-hermes', :path => '../node_modules/react-native/'
# + many more React Native pods
```

### 3.2 View Component

```swift
// REMOVE — WKWebView via UIViewRepresentable
struct EstateLogWebView: UIViewRepresentable {
    func makeUIView(context: Context) -> WKWebView {
        WKWebView(...)
    }
}

// REPLACE WITH — RCTRootView via UIViewRepresentable
struct EstateLogRNView: UIViewRepresentable {

    func makeUIView(context: Context) -> RCTRootView {
        let bridge = RCTBridge(
            delegate: AppDelegate.shared,
            launchOptions: nil
        )
        return RCTRootView(
            bridge: bridge,
            moduleName: "EstateLog",
            initialProperties: nil
        )
    }

    func updateUIView(_ view: RCTRootView, context: Context) {}
}
```

### 3.3 Coordinator → RCTBridgeModule

```swift
// REMOVE — Coordinator with WKScriptMessageHandler
// WKScriptMessageHandler receives JS postMessage calls

// REPLACE WITH — RCTBridgeModule
// NativeModule receives React Native NativeModules calls

@objc(EstateLogBridgeModule)
class EstateLogBridgeModule: NSObject, RCTBridgeModule {

    static func moduleName() -> String! { "EstateLogBridge" }

    var webBridgeRepository: WebBridgeRepository =
        DIContainer.shared.webBridgeRepository

    // Equivalent of WKScriptMessageHandler case "onBridgeReady"
    @objc func onBridgeReady() {
        webBridgeRepository.onBridgeReady()
    }

    // Equivalent of WKScriptMessageHandler case "saveOfflineEntry"
    @objc func saveOfflineEntry(
        _ fieldId: String,
        value: String
    ) {
        webBridgeRepository.onSaveOfflineEntry(
            fieldId: fieldId, value: value
        )
    }

    // Equivalent of WKScriptMessageHandler case "markAsSynced"
    @objc func markAsSynced(_ entryId: String) {
        webBridgeRepository.onMarkAsSynced(entryId: entryId)
    }
}
```

### 3.4 Native → JS Direction

```swift
// REMOVE — WKWebView evaluateJavaScript
webViewRef?.evaluateJavaScript(
    "window.onConnectivityChanged(false)"
)

// REPLACE WITH — RCTEventEmitter
bridge.eventDispatcher()
    .sendAppEvent(
        withName: "onConnectivityChanged",
        body: false
    )
```

---

## 4. What Changes in the JS Layer

### 4.1 Bridge Contract — JS Side

```javascript
// REMOVE — bridge.js (vanilla JS)
// window.AndroidBridge.saveOfflineEntry(fieldId, value)
// window.webkit.messageHandlers.iOSBridge.postMessage({...})
// window.onConnectivityChanged = (isOnline) => { }
// window.onSyncPendingData = (entries) => { }

// REPLACE WITH — NativeModule calls (React Native)
import { NativeModules, NativeEventEmitter } from 'react-native'

const { EstateLogBridge } = NativeModules
const emitter = new NativeEventEmitter(EstateLogBridge)

// JS → Native (was window.AndroidBridge.method())
EstateLogBridge.onBridgeReady()
EstateLogBridge.saveOfflineEntry(fieldId, value)
EstateLogBridge.markAsSynced(entryId)

// Native → JS (was window.onConnectivityChanged = ...)
emitter.addListener('onConnectivityChanged', (isOnline) => {
    AppState.setOnline(isOnline)
})

emitter.addListener('onSyncPendingData', (entries) => {
    SyncManager.sync(entries)
})

emitter.addListener('onVoiceNoteReady', (text) => {
    // populate active field
})

emitter.addListener('onNotificationTapped', (payload) => {
    Router.navigateFromPayload(payload)
})
```

### 4.2 App Entry Point

```javascript
// REMOVE — index.html with script tags
// No HTML entry point in React Native

// REPLACE WITH — index.js AppRegistry
import { AppRegistry } from 'react-native'
import App from './App'

// Name must match moduleName in ReactRootView / RCTRootView
AppRegistry.registerComponent('EstateLog', () => App)
```

### 4.3 Static Files

```
REMOVE:                         ADD:
────────────────────────        ────────────────────────
assets/index.html               index.js (RN entry point)
assets/style.css                App.js (root component)
assets/bridge.js                src/ (React Native screens)
assets/app.js                   package.json
                                node_modules/
                                metro.config.js

Built output placed in:
  Android: assets/index.android.bundle
  iOS:     main.jsbundle (in app bundle)
```

---

## 5. What Does NOT Change

### Native Shell — Unchanged

```
ShellViewModel.kt / ShellViewModel.swift
    ✓ All ShellIntent cases — unchanged
    ✓ All ShellState properties — unchanged
    ✓ All ShellEffect cases — unchanged
    ✓ handleIntent() logic — unchanged
    ✓ observeConnectivity() — unchanged
    ✓ observeBridgeEvents() — unchanged
    ✓ flushPendingOfflineEntries() — unchanged

ShellScreen.kt / ShellView.swift
    ✓ ConnectivityBanner — unchanged
    ✓ VoiceAssistantFAB — unchanged
    ✓ Effect handler structure — unchanged
      (only the implementation of each case changes)

All Repositories — unchanged
    ✓ WebBridgeRepository interface — unchanged
    ✓ WebBridgeRepositoryImpl — unchanged
    ✓ OfflineRepository — unchanged
    ✓ ConnectivityRepository — unchanged
    ✓ LocalStorage abstraction — unchanged

Koin / DIContainer — unchanged
    ✓ All bindings — unchanged

BridgeEvent sealed class / enum — unchanged
    ✓ All cases carry same data — unchanged

The bridge contract CONCEPT — unchanged
    ✓ JS → Native direction exists
    ✓ Native → JS direction exists
    ✓ Same events, same payloads
    ✓ Same data flow direction
    ✓ Same architectural principles
```

---

## 6. Side by Side Comparison

| Concept | Vanilla JS | React Native |
|---|---|---|
| View host | WebView | ReactRootView / RCTRootView |
| JS engine | V8 (Chromium) | Hermes |
| Entry point | index.html | AppRegistry.registerComponent |
| Static files | assets/ folder | Metro bundled .bundle file |
| Build tool | none | Metro bundler |
| JS → Native | window.AndroidBridge.method() | NativeModules.EstateLogBridge.method() |
| JS → Native (iOS) | window.webkit.messageHandlers | NativeModules (same JS syntax) |
| Native → JS | evaluateJavascript(jsString) | DeviceEventEmitter.emit(name, data) |
| Native → JS (iOS) | evaluateJavaScript(jsString) | RCTEventEmitter |
| Bridge class (Android) | WebBridge + @JavascriptInterface | NativeModule + @ReactMethod |
| Bridge class (iOS) | Coordinator + WKScriptMessageHandler | RCTBridgeModule + @objc func |
| Bridge registration (Android) | addJavascriptInterface() | ReactPackage |
| Bridge registration (iOS) | WKUserContentController.add() | RCTBridgeModule conformance |
| Threading (Android) | @JavascriptInterface — background thread | @ReactMethod — background thread (same) |
| Threading (iOS) | WKScriptMessageHandler — main thread | RCTBridgeModule — background thread (different) |
| Dependency | Built into Android/iOS SDK | react-android + hermes-android + CocoaPods |
| Additional tooling | None | Node.js, npm, Metro, Gradle plugin |

---

## 7. Migration Decision — Threading Note

One important difference when migrating to React Native:

```
@JavascriptInterface (Android)     @ReactMethod (Android)
────────────────────────────       ──────────────────────
Background thread                  Background thread
Same — no change needed            Same threading behaviour

WKScriptMessageHandler (iOS)       RCTBridgeModule (iOS)
────────────────────────────       ──────────────────────
Main thread                        Background thread
                                   DIFFERENT — needs
                                   DispatchQueue.main.async
                                   for UI updates
```

On iOS, switching from WebView to React Native changes the threading
model for incoming bridge calls. Any UI updates in the
`RCTBridgeModule` need explicit dispatch to the main thread —
the same requirement Android already has with `@ReactMethod`.

---

## 8. Summary — The Envelope Analogy

> The native shell is an envelope.
> What's inside the envelope doesn't change the envelope.

Whether the letter inside is written in:
- Vanilla HTML/JS — WebView reads it
- React (built) — WebView reads the built output
- Vue (built) — WebView reads the built output
- React Native — ReactRootView runs it

The envelope — ViewModel, repositories, MVI, effects,
DI, bridge contract concept — stays identical.

Only the mechanism at the boundary changes.
The architecture above the boundary is permanent.
