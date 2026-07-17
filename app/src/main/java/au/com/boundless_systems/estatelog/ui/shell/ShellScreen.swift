
struct ShellView: View {

    // @State keeps ViewModel alive
    @State private var viewModel = ShellViewModel(
        webBridgeRepository: DIContainer.shared.webBridgeRepository,
        offlineRepository: DIContainer.shared.offlineRepository,
        connectivityRepository: DIContainer.shared.connectivityRepository,
        speechRepository: DIContainer.shared.speechRepository
    )

    @State private var webViewRef: WKWebView? = nil

    var body: some View {
        ZStack {
            EstateLogWebView(
                viewModel: viewModel,
                onWebViewCreated: { webView in
                    // Capture WebView reference at shell level
                    webViewRef = webView
                }
            )
            .ignoresSafeArea()

            // Connectivity banner
            VStack {
                if !viewModel.isOnline {
                    ConnectivityBanner()
                }
                Spacer()
            }

            // FAB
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
        // Handle effects at shell level — equivalent of LaunchedEffect
        .onChange(of: viewModel.pendingEffects) { _, effects in
            guard !effects.isEmpty else { return }
            viewModel.pendingEffects = []
            effects.forEach { effect in
                handleEffect(effect)
            }
        }
    }

    // Effect handler at shell level
    // Equivalent of LaunchedEffect collect block in Android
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
        case .webViewGoBack:
            webViewRef?.goBack()
        case .showSnackbar(let message):
            // iOS equivalent — show an alert or toast
            viewModel.snackbarMessage = message
        }
    }
}

struct EstateLogWebView: UIViewRepresentable {

    var viewModel: ShellViewModel
     var onWebViewCreated: (WKWebView) -> Void  // ← callback

    // Coordinator acts as delegate
    // equivalent of WebViewClient on Android
    func makeCoordinator() -> Coordinator {
        Coordinator(viewModel: viewModel)
    }

    // makeUIView = AndroidView factory lambda
    // Called ONCE to create the view
    func makeUIView(context: Context) -> WKWebView
    {

        // Configure the bridge
        // Equivalent of addJavascriptInterface
        let contentController = WKUserContentController()
        contentController.add(
            context.coordinator,  // Coordinator is the handler
            name: "iOSBridge"     // window.webkit.messageHandlers.iOSBridge
        )

        let config = WKWebViewConfiguration()
        config.userContentController = contentController

        let webView = WKWebView(
            frame: .zero,
            configuration: config
        )

        // Wire navigation delegate
        // Equivalent of WebViewClient
        webView.navigationDelegate = context.coordinator

        // Store reference in coordinator
        // so effects can call evaluateJavaScript
        context.coordinator.webView = webView

        // Load from bundle — equivalent of
        // loadUrl("file:///android_asset/index.html")
        if let url = Bundle.main.url(
            forResource: "index",
            withExtension: "html"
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
        // Only view-specific updates here if needed
    }
}


