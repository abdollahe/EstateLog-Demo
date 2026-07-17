package au.com.boundless_systems.estatelog.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import au.com.boundless_systems.estatelog.KEY_NOTIFICATION_PAYLOAD
import au.com.boundless_systems.estatelog.MainActivity
import au.com.boundless_systems.estatelog.R
import com.google.firebase.messaging.FirebaseMessagingService

import com.google.firebase.messaging.RemoteMessage
import com.google.gson.Gson

// notifications/EstateLogFirebaseService.kt
class EstateLogFirebaseService : FirebaseMessagingService() {

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    override fun onMessageReceived(message: RemoteMessage) {
        // App in foreground OR background
        // Build and show system notification
        val payload = message.data

        val intent = Intent(this, MainActivity::class.java).apply {
            // Pass FCM payload to Activity
            putExtra(
                KEY_NOTIFICATION_PAYLOAD,
                Gson().toJson(payload)
            )
            // Ensures existing Activity instance is used
            // rather than creating a new one
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(payload["title"] ?: "New Notification")
            .setContentText(payload["message"] ?: "")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(this)
            .notify(System.currentTimeMillis().toInt(), notification)
    }

    override fun onNewToken(token: String) {
        // Send updated FCM token to backend
        // So backend can target this device
    }

    companion object {
        const val CHANNEL_ID = "estatelog_channel"
    }
}