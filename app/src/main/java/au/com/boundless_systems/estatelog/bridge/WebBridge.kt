package au.com.boundless_systems.estatelog.bridge

import android.webkit.JavascriptInterface
import au.com.boundless_systems.estatelog.data.web.WebBridgeRepository


class WebBridge(
    private val repository: WebBridgeRepository
) {
    @JavascriptInterface
    fun onBridgeReady() {
        repository.onBridgeReady()
    }

    @JavascriptInterface
    fun saveOfflineEntry(fieldId: String, value: String) {
        repository.onSaveOfflineEntry(fieldId, value)
    }

    @JavascriptInterface
    fun markAsSynced(entryId: String) {
        repository.onMarkAsSynced(entryId)
    }
}