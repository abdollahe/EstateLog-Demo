// bridge/Coordinator.swift
import WebKit

class Coordinator: NSObject,
    WKNavigationDelegate,
    WKScriptMessageHandler {

    // Reference to WebBridgeRepository — NOT ShellViewModel
    // Equivalent of WebBridge.kt holding WebBridgeRepository
    // Coordinator emits events into the repository stream
    // ShellViewModel collects from the same stream independently
    private let webBridgeRepository: WebBridgeRepository

    // Weak reference to WebView for back navigation tracking
    // weak — avoids retain cycle
    // Coordinator is registered as WKWebView delegate
    // if Coordinator held strong ref to WKWebView — retain cycle
    private weak var webView: WKWebView?

    init(webBridgeRepository: WebBridgeRepository) {
        self.webBridgeRepository = webBridgeRepository
    }

    // ─── WKNavigationDelegate ────────────────────────
    // Equivalent of WebViewClient on Android

    // Page finished loading
    // Equivalent of onPageFinished()
    // Note: JS may not be ready yet
    // We wait for iOSBridge.onBridgeReady() from web app
    func webView(
        _ webView: WKWebView,
        didFinish navigation: WKNavigation!
    ) {
        // Page DOM loaded — JS initialising
        // Bridge ready signal comes separately via onBridgeReady
        print("[EstateLog] WebView page finished loading")
    }

    // Page failed to load
    // Equivalent of onReceivedError()
    func webView(
        _ webView: WKWebView,
        didFail navigation: WKNavigation!,
        withError error: Error
    ) {
        print("[EstateLog] WebView navigation failed: \(error)")
    }

    func webView(
        _ webView: WKWebView,
        didFailProvisionalNavigation navigation: WKNavigation!,
        withError error: Error
    ) {
        print("[EstateLog] WebView provisional navigation failed: \(error)")
    }

    // Track navigation history for back gesture handling
    // Equivalent of doUpdateVisitedHistory() in WebViewClient
    // Called every time WebView commits a navigation
    func webView(
        _ webView: WKWebView,
        didCommit navigation: WKNavigation!
    ) {
        // Store weak reference for back navigation
        self.webView = webView

        // Emit bridge event for back stack state change
        // ShellViewModel collects and updates state
        webBridgeRepository.onWebViewHistoryChanged(
            canGoBack: webView.canGoBack
        )
    }

    // ─── WKScriptMessageHandler ──────────────────────
    // Equivalent of @JavascriptInterface on Android
    // Called when JS calls:
    // window.webkit.messageHandlers.iOSBridge.postMessage({...})
    //
    // Key difference from Android:
    // Android @JavascriptInterface — fires on background thread
    //   needs coroutine to switch to main
    // iOS WKScriptMessageHandler — fires on main thread
    //   @MainActor not strictly needed but explicit for clarity

    func userContentController(
        _ userContentController: WKUserContentController,
        didReceive message: WKScriptMessage
    ) {
        // message.name = "iOSBridge" — the registered handler name
        // message.body = payload from JS postMessage({...})

        // Guard — body must be a dictionary with action field
        // Equivalent of parsing action in WebBridge.kt
        guard let body = message.body as? [String: Any],
              let action = body["action"] as? String
        else {
            print("[EstateLog] Invalid bridge message: \(message.body)")
            return
        }

        print("[EstateLog] Bridge received action: \(action)")

        // Route to WebBridgeRepository
        // Equivalent of WebBridge.kt delegating to repository
        // Repository emits into AsyncStream
        // ShellViewModel collects via observeBridgeEvents()
        switch action {

        case "onBridgeReady":
            // JS fully loaded — safe to inject via evaluateJavaScript
            // Equivalent of @JavascriptInterface fun onBridgeReady()
            webBridgeRepository.onBridgeReady()

        case "saveOfflineEntry":
            // Agent submitted a field while offline
            // Equivalent of @JavascriptInterface fun saveOfflineEntry()
            guard let fieldId = body["fieldId"] as? String,
                  let value = body["value"] as? String
            else {
                print("[EstateLog] saveOfflineEntry — missing params")
                return
            }
            webBridgeRepository.onSaveOfflineEntry(
                fieldId: fieldId,
                value: value
            )

        case "markAsSynced":
            // Web app successfully synced entry to backend
            // Equivalent of @JavascriptInterface fun markAsSynced()
            guard let entryId = body["entryId"] as? String
            else {
                print("[EstateLog] markAsSynced — missing entryId")
                return
            }
            webBridgeRepository.onMarkAsSynced(entryId: entryId)

        default:
            print("[EstateLog] Unknown bridge action: \(action)")
        }
    }
}