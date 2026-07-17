package au.com.boundless_systems.estatelog.model

import com.google.gson.Gson

data class DeepLink(
    val screen: String,
    val contactId: String?,
    val propertyId: String?,
    val message: String?
) {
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