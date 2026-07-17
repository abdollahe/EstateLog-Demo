package au.com.boundless_systems.estatelog.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import au.com.boundless_systems.estatelog.bridge.WebBridge
import au.com.boundless_systems.estatelog.data.web.WebBridgeRepository
import au.com.boundless_systems.estatelog.data.web.WebBridgeRepositoryImpl
import au.com.boundless_systems.estatelog.data.connectivity.ConnectivityRepository
import au.com.boundless_systems.estatelog.data.connectivity.ConnectivityRepositoryImpl
import au.com.boundless_systems.estatelog.data.offline.OfflineRepository
import au.com.boundless_systems.estatelog.data.offline.OfflineRepositoryImpl
import au.com.boundless_systems.estatelog.data.speech.SpeechRepository
import au.com.boundless_systems.estatelog.data.speech.SpeechRepositoryImpl
import au.com.boundless_systems.estatelog.data.storage.DataStoreLocalStorage
import au.com.boundless_systems.estatelog.data.storage.LocalStorage
import au.com.boundless_systems.estatelog.ui.shell.ShellViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

val appModule = module {

    // Application-scoped coroutine scope
    // Outlives any ViewModel
    // Critical for WebBridgeRepository
    single<CoroutineScope> {
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    // DataStore
    single {
        PreferenceDataStoreFactory.create {
            get<Context>().preferencesDataStoreFile("estatelog_prefs")
        }
    }

    // Repositories
    single<WebBridgeRepository> { WebBridgeRepositoryImpl(get()) }

    single { WebBridge(get()) }

    single<OfflineRepository> {
        OfflineRepositoryImpl(get())
    }

    single<ConnectivityRepository> {
        ConnectivityRepositoryImpl(get())
    }

    single<SpeechRepository> {
        SpeechRepositoryImpl(get())
    }

    // LocalStorage — DataStore implementation
    // Swap this single line to change storage technology
    single<LocalStorage> { DataStoreLocalStorage(get()) }

    viewModel {
        ShellViewModel(
            webBridgeRepository = get(),
            offlineRepository = get(),
            connectivityRepository = get(),
            speechRepository = get(),
        )
    }

}