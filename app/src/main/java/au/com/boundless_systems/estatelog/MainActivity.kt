package au.com.boundless_systems.estatelog

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import au.com.boundless_systems.estatelog.model.NotificationPayload
import au.com.boundless_systems.estatelog.ui.shell.ShellIntent
import au.com.boundless_systems.estatelog.ui.shell.ShellScreen
import au.com.boundless_systems.estatelog.ui.shell.ShellViewModel
import au.com.boundless_systems.estatelog.ui.theme.EstateLogTheme
import org.koin.androidx.viewmodel.ext.android.viewModel

const val KEY_NOTIFICATION_PAYLOAD = "notification_payload"
class MainActivity : ComponentActivity() {


    private val viewModel: ShellViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(enabled = true) {
                override fun handleOnBackPressed() {
                    if (viewModel.state.value.webViewCanGoBack) {
                        viewModel.handleIntent(ShellIntent.BackPressed)
                    } else {
                        // Disable this callback temporarily
                        // then trigger system back
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        )


        // Handle notification tap when app was killed
        // Intent carries the FCM payload as extras
        intent?.let { handleIncomingIntent(it) }


        enableEdgeToEdge()

        setContent {
            EstateLogTheme {
                val snackbarHostState = remember { SnackbarHostState() }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState)
                    }
                ) { innerPadding ->
                    ShellScreen(
                        modifier = Modifier.padding(innerPadding),
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
        }
    }

    // Called when app is already running and
    // brought to foreground via notification tap
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Update the activity's intent
        // so getIntent() returns the new one
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent) {
        val notificationPayload = intent
            .getStringExtra(KEY_NOTIFICATION_PAYLOAD)

        Log.d("EstateLog", "Raw payload received: $notificationPayload")

        notificationPayload?.let { json ->
            try {
                val payload = NotificationPayload.fromJson(json)
                viewModel.handleIntent(
                    ShellIntent.NotificationTapped(payload)
                )
            } catch (e: Exception) {
                Log.e("EstateLog", "Failed to parse payload: $json", e)
            }
        }
    }

}
