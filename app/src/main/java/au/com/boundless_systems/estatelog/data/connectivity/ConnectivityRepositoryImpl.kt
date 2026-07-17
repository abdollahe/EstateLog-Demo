package au.com.boundless_systems.estatelog.data.connectivity

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart

// data/connectivity/ConnectivityRepositoryImpl.kt
class ConnectivityRepositoryImpl(
    private val context: Context
) : ConnectivityRepository {

    private val connectivityManager = context
        .getSystemService(Context.CONNECTIVITY_SERVICE)
            as ConnectivityManager

    override val connectivityFlow: Flow<Boolean> = callbackFlow {

        trySend(isCurrentlyOnline())

        val callback = object
            : ConnectivityManager.NetworkCallback() {

            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(false)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities
            ) {
                val hasInternet = capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET
                ) && capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_VALIDATED
                )
                trySend(hasInternet)
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        connectivityManager.registerNetworkCallback(request, callback)

        awaitClose {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }
        .distinctUntilChanged()
        // Split the flow based on whether
        // connection is lost or restored
        // Each path has different timing behaviour
        .flatMapLatest { isOnline ->
            if (!isOnline) {
                // Lost — emit immediately
                // Agent needs to know right now
                flowOf(false)
            } else {
                // Restored — debounce for 2 seconds
                // Wait for signal to stabilise
                // before triggering sync
                flowOf(true).onStart {
                    delay(DEBOUNCE_DURATION_MS)
                }
            }
        }
        .distinctUntilChanged()

    override fun isCurrentlyOnline(): Boolean {
        val network = connectivityManager.activeNetwork
            ?: return false
        val capabilities = connectivityManager
            .getNetworkCapabilities(network)
            ?: return false
        return capabilities.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        ) && capabilities.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_VALIDATED
        )
    }

    companion object {
        // 2 seconds of stable connection
        // before we consider it genuinely restored
        private const val DEBOUNCE_DURATION_MS = 2000L
    }
}