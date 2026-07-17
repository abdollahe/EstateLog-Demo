package au.com.boundless_systems.estatelog.data.connectivity

import kotlinx.coroutines.flow.Flow

interface ConnectivityRepository {
    val connectivityFlow: Flow<Boolean>
    fun isCurrentlyOnline(): Boolean
}