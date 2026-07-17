package au.com.boundless_systems.estatelog.model

import com.google.gson.Gson

// model/NotificationPayload.kt
data class NotificationPayload(
    val type: String,
    val screen: String,
    val contactId: String?,
    val propertyId: String?,
    val message: String?
) {
    companion object {
        fun fromJson(json: String): NotificationPayload =
            Gson().fromJson(json, NotificationPayload::class.java)
    }
}