package au.com.boundless_systems.estatelog.ui.shell

import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import au.com.boundless_systems.estatelog.bridge.WebBridge
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import au.com.boundless_systems.estatelog.BuildConfig
import au.com.boundless_systems.estatelog.ui.components.ConnectivityBanner
import au.com.boundless_systems.estatelog.ui.components.VoiceAssistantFAB

@Composable
fun ShellScreen(
    modifier: Modifier = Modifier,
    viewModel: ShellViewModel = koinViewModel(),
    webBridge: WebBridge = koinInject(),
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // WebView reference held safely in Compose memory
    // Never leaves the UI layer
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    // Lifecycle owner for wiring WebView lifecycle
    val lifecycleOwner = LocalLifecycleOwner.current

    // Collect one-shot effects from ViewModel
    // Identical pattern to navigation effects in MVI
    LaunchedEffect(Unit) {
        viewModel.effect.collect { effect ->
            when (effect) {

                is ShellEffect.InjectConnectivity -> {
                    val js = "window.onConnectivityChanged(${effect.isOnline})"
                    Log.d("EstateLog", "Injecting JS: $js")
                    Log.d("EstateLog", "WebView ref null? ${webViewRef.value == null}")
                    webViewRef.value?.evaluateJavascript(
                        "window.onConnectivityChanged(${effect.isOnline})",
                        null
                    )
                }

                is ShellEffect.PushPendingEntries -> {
                    webViewRef.value?.evaluateJavascript(
                        "window.onSyncPendingData(${effect.entriesJson})",
                        null
                    )
                }

                is ShellEffect.InjectVoiceNote -> {
                    webViewRef.value?.evaluateJavascript(
                        "window.onVoiceNoteReady('${effect.text}')",
                        null
                    )
                }

                is ShellEffect.InjectNotificationPayload -> {
                    webViewRef.value?.evaluateJavascript(
                        "window.onNotificationTapped(${effect.payloadJson})",
                        null
                    )
                }

                is ShellEffect.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(
                        message = effect.message,
                        duration = SnackbarDuration.Short
                    )
                }

                else -> {}
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {

        // WebView hosted via AndroidView
        AndroidView(
            factory = { context ->
                WebView(context).apply {

                    // WebView settings
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadWithOverviewMode = true
                        useWideViewPort = true
                    }

                    WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

                    // Wire the bridge
                    // "AndroidBridge" must match window.AndroidBridge in JS
                    addJavascriptInterface(
                        webBridge,
                        "AndroidBridge"
                    )

                    // WebViewClient to intercept page events
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(
                            view: WebView?,
                            url: String?
                        ) {
                            // Page loaded — but JS may not be ready yet
                            // We wait for window.AndroidBridge.onBridgeReady()
                            // from the web app itself
                        }
                    }

                    // Store reference safely
                    webViewRef.value = this

                    loadUrl("file:///android_asset/index.html")
                }

            },
            update = { _ ->
                // Only view-specific updates here if needed
            },
            modifier = Modifier.fillMaxSize()
        )

        // Connectivity banner — overlaid natively above WebView
        if (!state.isOnline) {
            ConnectivityBanner(
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        // Stateful FAB — drives voice assistant
        VoiceAssistantFAB(
            isActive = state.voiceAssistantActive,
            onTap = {
                viewModel.handleIntent(ShellIntent.VoiceFabTapped)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    // Wire WebView lifecycle to Activity lifecycle
    // Prevents WebView playing audio/video in background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME ->
                    webViewRef.value?.onResume()

                Lifecycle.Event.ON_PAUSE ->
                    webViewRef.value?.onPause()

                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewRef.value?.destroy()
            webViewRef.value = null // clear for garbage collection
        }
    }
}



