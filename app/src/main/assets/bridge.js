// bridge.js
// The ONLY place the web app talks to native
// JS side of the bridge contract

const NativeBridge = {

    // Detect which platform we're on
    isAndroid: () => typeof window.AndroidBridge !== 'undefined',
    isIOS: () => typeof window.webkit !== 'undefined' &&
                 typeof window.webkit.messageHandlers !== 'undefined',
    isNative: () => NativeBridge.isAndroid() || NativeBridge.isIOS(),

    // Signal to native that JS is ready
    // Native holds queued events until this fires
    notifyReady: () => {
        if (NativeBridge.isAndroid()) {
            window.AndroidBridge.onBridgeReady()
        } else if (NativeBridge.isIOS()) {
            window.webkit.messageHandlers.iOSBridge
                .postMessage({ action: 'onBridgeReady' })
        }
        console.log('[Bridge] Ready signal sent to native')
    },

    // Save field value when offline
    saveOfflineEntry: (fieldId, value) => {
        if (NativeBridge.isAndroid()) {
            window.AndroidBridge.saveOfflineEntry(fieldId, value)
        } else if (NativeBridge.isIOS()) {
            window.webkit.messageHandlers.iOSBridge
                .postMessage({
                    action: 'saveOfflineEntry',
                    fieldId: fieldId,
                    value: value
                })
        } else {
            // Browser fallback
            const pending = JSON.parse(
                localStorage.getItem('pending') || '[]'
            )
            pending.push({ fieldId, value, id: Date.now().toString() })
            localStorage.setItem('pending', JSON.stringify(pending))
        }
        console.log(`[Bridge] saveOfflineEntry: ${fieldId} = ${value}`)
    },

    // Confirm entry synced — native deletes from DataStore
    markAsSynced: (entryId) => {
        if (NativeBridge.isAndroid()) {
            window.AndroidBridge.markAsSynced(entryId)
        } else if (NativeBridge.isIOS()) {
            window.webkit.messageHandlers.iOSBridge
                .postMessage({
                    action: 'markAsSynced',
                    entryId: entryId
                })
        }
        console.log(`[Bridge] markAsSynced: ${entryId}`)
    }
}

// ─── Native → Web contract ───────────────────────────────
// These functions are called BY native INTO the web app
// Native calls: webView.evaluateJavascript("window.onXxx()")

// Called by native when connectivity changes
window.onConnectivityChanged = (isOnline) => {
    console.log(`[Bridge] onConnectivityChanged: ${isOnline}`)
    // Guard — AppState might not be ready
    if (typeof AppState !== 'undefined') {
        AppState.setOnline(isOnline)
    } else {
        console.error('[Bridge] AppState not ready yet')
    }
}
// Called by native after sync — passes pending entries
window.onSyncPendingData = async (pendingEntries) => {
    console.log('[Bridge] onSyncPendingData:', pendingEntries)
    await SyncManager.sync(pendingEntries)
}

// Called by native on notification tap — deep link
window.onNotificationTapped = (payload) => {
    console.log('[Bridge] onNotificationTapped:', payload)
    Router.navigateFromPayload(payload)
}

// Called by native when voice transcription completes
window.onVoiceNoteReady = (transcribedText) => {
    console.log('[Bridge] onVoiceNoteReady:', transcribedText)
    // Try active field first, fall back to dashboard note field
    const activeField = document.activeElement instanceof HTMLTextAreaElement
        ? document.activeElement
        : document.getElementById('dashboard-note-field')
    if (activeField) {
        activeField.value = transcribedText
        activeField.dispatchEvent(new Event('input'))
    }
}