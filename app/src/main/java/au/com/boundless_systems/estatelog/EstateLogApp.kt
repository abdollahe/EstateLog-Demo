package au.com.boundless_systems.estatelog

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import au.com.boundless_systems.estatelog.di.appModule
import au.com.boundless_systems.estatelog.notifications.NotificationSimulationReceiver
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext.startKoin
import org.koin.core.logger.Level


class EstateLogApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@EstateLogApp)

            androidLogger(Level.DEBUG)

            modules(appModule)
        }

        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NotificationSimulationReceiver.CHANNEL_ID,
                "EstateLog Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Property enquiry notifications"
            }
            val manager = getSystemService(
                NotificationManager::class.java
            )
            manager.createNotificationChannel(channel)
        }
    }
}