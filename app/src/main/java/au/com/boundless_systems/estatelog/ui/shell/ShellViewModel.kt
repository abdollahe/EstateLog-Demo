package au.com.boundless_systems.estatelog.ui.shell

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import au.com.boundless_systems.estatelog.BuildConfig
import au.com.boundless_systems.estatelog.bridge.BridgeEvent
import au.com.boundless_systems.estatelog.data.web.WebBridgeRepository
import au.com.boundless_systems.estatelog.data.connectivity.ConnectivityRepository
import au.com.boundless_systems.estatelog.data.offline.OfflineRepository
import au.com.boundless_systems.estatelog.data.offline.PendingEntry
import au.com.boundless_systems.estatelog.data.speech.SpeechRepository
import au.com.boundless_systems.estatelog.data.speech.SpeechResult
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


class ShellViewModel (
    private val webBridgeRepository: WebBridgeRepository,
    private val offlineRepository: OfflineRepository,
    private val connectivityRepository: ConnectivityRepository,
    private val speechRepository: SpeechRepository
) : ViewModel() {

    // -------------------------------------------
    // STATE
    // -------------------------------------------
    private val _state = MutableStateFlow(ShellState())
    val state: StateFlow<ShellState> = _state.asStateFlow()

    // -------------------------------------------
    // EFFECTS
    // One-shot channel — same pattern as navigation
    // -------------------------------------------
    private val _effect = Channel<ShellEffect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    init {
        observeConnectivity()
        observeBridgeEvents()
    }

    // -------------------------------------------
    // INTENT HANDLER — single entry point
    // all events from UI and system flow through here
    // -------------------------------------------
    fun handleIntent(intent: ShellIntent) {
        when (intent) {

            // ----- WebView Lifecycle -----

            is ShellIntent.WebViewReady -> {
                _state.update { it.copy(webViewReady = true) }

                viewModelScope.launch {

                    Log.d("EstateLog", "WebViewReady — isOnline: ${_state.value.isOnline}")

                    // WebView just became ready
                    // Inject CURRENT connectivity state immediately
                    // Corrects any effect that fired before WebView was ready
                    _effect.send(
                        ShellEffect.InjectConnectivity(_state.value.isOnline)
                    )

                    // Pending deep link
                    _state.value.pendingDeepLink?.let { deepLink ->
                        dispatchDeepLink(deepLink)
                        _state.update { it.copy(pendingDeepLink = null) }
                    }

                    // Flush pending entries if online
                    if (_state.value.isOnline) {
                        flushPendingOfflineEntries()
                    }
                }
            }

            is ShellIntent.WebViewHistoryChanged -> {
                _state.update {
                    it.copy(webViewCanGoBack = intent.canGoBack)
                }
            }

            is ShellIntent.BackPressed -> {
                viewModelScope.launch {
                    _effect.send(ShellEffect.WebViewGoBack)
                }
            }

            // ----- Connectivity -----

            is ShellIntent.ConnectivityChanged -> {
                val wasOffline = !_state.value.isOnline
                _state.update { it.copy(isOnline = intent.isOnline) }

                viewModelScope.launch {
                    // Only inject if WebView is ready
                    // If not ready — WebViewReady will inject correct state
                    if (_state.value.webViewReady) {
                        _effect.send(
                            ShellEffect.InjectConnectivity(intent.isOnline)
                        )
                    }

                    if (intent.isOnline && wasOffline) {
                        flushPendingOfflineEntries()
                    }
                }
            }

            // ----- Notifications and Deep Linking -----

            is ShellIntent.NotificationTapped -> {
                val deepLink = DeepLink
                    .fromNotificationPayload(intent.payload)

                if (_state.value.webViewReady) {
                    // WebView ready — dispatch immediately
                    dispatchDeepLink(deepLink)
                } else {
                    // WebView not ready yet — hold in state
                    // Will be dispatched when WebViewReady fires
                    _state.update {
                        it.copy(pendingDeepLink = deepLink)
                    }
                }
            }

            // ----- Voice Assistant -----

            is ShellIntent.VoiceFabTapped -> {
                if (_state.value.voiceAssistantActive) {
                    // Currently recording — stop
                    if (BuildConfig.DEBUG) {
                        // Mock — trigger result immediately on stop tap
                        _state.update { it.copy(voiceAssistantActive = false) }
                        viewModelScope.launch {
                            _effect.send(
                                ShellEffect.InjectVoiceNote(
                                    "Buyer very interested in 42 George St — follow up Thursday"
                                )
                            )
                        }
                    } else {
                        // Real — stop recogniser
                        speechRepository.stopListening()
                        _state.update { it.copy(voiceAssistantActive = false) }
                    }
                } else {
                    // Not recording — start
                    _state.update { it.copy(voiceAssistantActive = true) }
                    if (!BuildConfig.DEBUG) {
                        startVoiceRecognition()
                    }
                }
            }

            is ShellIntent.VoiceNoteCompleted -> {
                _state.update {
                    it.copy(voiceAssistantActive = false)
                }
                viewModelScope.launch {
                    _effect.send(
                        ShellEffect.InjectVoiceNote(intent.transcribedText)
                    )
                }
            }

            // ----- Offline Sync -----

            is ShellIntent.OfflineEntrySaveRequested -> {
                viewModelScope.launch(Dispatchers.IO) {
                    offlineRepository.save(
                        PendingEntry(
                            fieldId = intent.fieldId,
                            value = intent.value,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    _state.update { it.copy(
                        pendingSyncCount = it.pendingSyncCount + 1
                    )}
                }
            }

            is ShellIntent.EntrySynced -> {
                viewModelScope.launch(Dispatchers.IO) {
                    offlineRepository.delete(intent.entryId)
                    _state.update { it.copy(
                        pendingSyncCount = it.pendingSyncCount - 1
                    )}
                }
            }
        }
    }

    // -------------------------------------------
    // PRIVATE HELPERS
    // -------------------------------------------

    private fun observeConnectivity() {
        viewModelScope.launch {
            connectivityRepository.connectivityFlow.collect { isOnline ->
                handleIntent(ShellIntent.ConnectivityChanged(isOnline))
            }
        }
    }

    private fun observeBridgeEvents() {
        viewModelScope.launch {
            // Channel.UNLIMITED in repo guarantees
            // no events lost during ViewModel recreation
            webBridgeRepository.bridgeEvents.collect { event ->
                when (event) {
                    is BridgeEvent.BridgeReady ->
                        handleIntent(ShellIntent.WebViewReady)

                    is BridgeEvent.SaveOfflineEntry ->
                        handleIntent(
                            ShellIntent.OfflineEntrySaveRequested(
                                fieldId = event.fieldId,
                                value = event.value
                            )
                        )

                    is BridgeEvent.MarkAsSynced ->
                        handleIntent(
                            ShellIntent.EntrySynced(event.entryId)
                        )
                }
            }
        }
    }

    private fun dispatchDeepLink(deepLink: DeepLink) {
        viewModelScope.launch {
            _effect.send(
                ShellEffect.InjectDeepLink(deepLink.toJson())
            )
        }
    }

    private fun flushPendingOfflineEntries() {
        viewModelScope.launch(Dispatchers.IO) {
            val pending = offlineRepository.getPendingEntries()
            if (pending.isNotEmpty()) {
                val json = Gson().toJson(pending)
                _effect.send(ShellEffect.PushPendingEntries(json))
            }
        }
    }

    private fun startVoiceRecognition() {
        viewModelScope.launch {
            speechRepository.startListening()
                .collect { result ->
                    when (result) {
                        is SpeechResult.Success -> {
                            // Happy path — inject into WebView
                            handleIntent(
                                ShellIntent.VoiceNoteCompleted(
                                    result.text
                                )
                            )
                        }
                        is SpeechResult.Error -> {
                            // Error path — reset FAB, show snackbar
                            Log.e(
                                "EstateLog",
                                "Speech error ${result.code}: ${result.message}"
                            )
                            _state.update {
                                it.copy(voiceAssistantActive = false)
                            }
                            _effect.send(
                                ShellEffect.ShowSnackbar(result.message)
                            )
                        }
                    }
                }
        }
    }
}