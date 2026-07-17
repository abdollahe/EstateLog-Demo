// ShellIntent.swift
// Equivalent of sealed class ShellIntent in Kotlin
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
// Equivalent of sealed class ShellEffect in Kotlin
enum ShellEffect {
    case webViewGoBack
    case injectConnectivity(Bool)
    case injectDeepLink(String)
    case injectNotificationPayload(String)
    case pushPendingEntries(String)
    case injectVoiceNote(String)
    case showSnackbar(String)
}