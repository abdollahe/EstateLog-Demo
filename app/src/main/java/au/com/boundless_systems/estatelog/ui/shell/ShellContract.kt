package au.com.boundless_systems.estatelog.ui.shell

import au.com.boundless_systems.estatelog.model.NotificationPayload
import com.google.gson.Gson

// -------------------------------------------
// STATE
// -------------------------------------------
data class ShellState(
    val isOnline: Boolean = true,
    val webViewReady: Boolean = false,
    val webViewCanGoBack: Boolean = false,
    val voiceAssistantActive: Boolean = false,
    val pendingSyncCount: Int = 0,
    // Holds payload if notification arrived
    // before WebView was ready
    val pendingDeepLink: DeepLink? = null
)

// -------------------------------------------
// DEEP LINK MODEL
// -------------------------------------------
data class DeepLink(
    val screen: String,        // "contact_detail"
    val contactId: String?,    // "C-1234"
    val propertyId: String?,   // "P-5678"
    val message: String?       // notification message
)
{
    // Serialises to JS function call argument
    fun toJson(): String = Gson().toJson(this)

    companion object {
        fun fromNotificationPayload(
            payload: NotificationPayload
        ): DeepLink = DeepLink(
            screen = payload.screen,
            contactId = payload.contactId,
            propertyId = payload.propertyId,
            message = payload.message
        )
    }
}

// -------------------------------------------
// INTENTS — all possible events
// -------------------------------------------
sealed class ShellIntent {

    // WebView lifecycle
    object WebViewReady : ShellIntent()
    data class WebViewHistoryChanged(
        val canGoBack: Boolean
    ) : ShellIntent()
    object BackPressed : ShellIntent()

    // Connectivity
    data class ConnectivityChanged(
        val isOnline: Boolean
    ) : ShellIntent()

    // Notifications and deep linking
    data class NotificationTapped(
        val payload: NotificationPayload
    ) : ShellIntent()

    // Voice assistant
    object VoiceFabTapped : ShellIntent()
    data class VoiceNoteCompleted(
        val transcribedText: String
    ) : ShellIntent()

    // Offline sync
    data class OfflineEntrySaveRequested(
        val fieldId: String,
        val value: String
    ) : ShellIntent()
    data class EntrySynced(
        val entryId: String
    ) : ShellIntent()
}

// -------------------------------------------
// EFFECTS — one shot events
// -------------------------------------------
sealed class ShellEffect {

    // WebView navigation
    object WebViewGoBack : ShellEffect()

    // WebView injections
    data class InjectConnectivity(
        val isOnline: Boolean
    ) : ShellEffect()

    data class InjectDeepLink(
        val deepLinkJson: String
    ) : ShellEffect()

    // Full notification payload — distinct from deep link
    // Web app may want to show notification banner
    // update activity feed, or highlight new enquiry
    // in addition to navigation
    data class InjectNotificationPayload(
        val payloadJson: String
    ) : ShellEffect()

    data class PushPendingEntries(
        val entriesJson: String
    ) : ShellEffect()

    data class InjectVoiceNote(
        val text: String
    ) : ShellEffect()

    data class ShowSnackbar(val message: String) : ShellEffect()
}