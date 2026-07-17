package au.com.boundless_systems.estatelog.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import au.com.boundless_systems.estatelog.KEY_NOTIFICATION_PAYLOAD
import au.com.boundless_systems.estatelog.MainActivity


class NotificationSimulationReceiver : BroadcastReceiver() {

    @RequiresPermission(Manifest.permission.POST_NOTIFICATIONS)
    override fun onReceive(context: Context, intent: Intent) {
        Log.d("EstateLog", "NotificationSimulationReceiver.onReceive fired")

        val payloadJson = intent.getStringExtra("payload")
        Log.d("EstateLog", "Payload: $payloadJson")

        if (payloadJson == null) {
            Log.e("EstateLog", "Payload is null — returning")
            return
        }

        Log.d("EstateLog", "Building notification...")

        val notificationIntent = Intent(context, MainActivity::class.java)
            .apply {
                putExtra(KEY_NOTIFICATION_PAYLOAD, payloadJson)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NEW_TASK
            }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        Log.d("EstateLog", "PendingIntent created")

        val notification = NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("New Enquiry")
            .setContentText("John Smith — 42 George St")
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        Log.d("EstateLog", "Notification built")

        val notificationManager = NotificationManagerCompat.from(context)

        Log.d("EstateLog", "Are notifications enabled: ${notificationManager.areNotificationsEnabled()}")

        notificationManager.notify(1001, notification)

        Log.d("EstateLog", "notify() called")
    }
    companion object {
        const val ACTION = "com.estatelog.PUSH_NOTIFICATION"
        const val CHANNEL_ID = "estatelog_channel"
    }
}