@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.di

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import androidx.credentials.CredentialManager
import coil.ImageLoader
import coil.decode.SvgDecoder
import com.apollographql.cache.normalized.FetchPolicy
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.DefaultAuthentication
import dev.johnoreilly.confetti.decompose.ConferenceRefresh
import dev.johnoreilly.confetti.wear.auth.WearAuthentication
import dev.johnoreilly.confetti.wear.components.wearPhotoUrl
import dev.johnoreilly.confetti.wear.networks.WearNetworkRules
import dev.johnoreilly.confetti.wear.networks.isOnLte
import dev.johnoreilly.confetti.wear.settings.PhoneRequests
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.settings.WearPreferencesStore
import dev.johnoreilly.confetti.wear.widget.CachedConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.CoilSpeakerPhotos
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import dev.johnoreilly.confetti.wear.widget.WidgetRefreshWorker
import dev.johnoreilly.confetti.wear.work.WearConferenceSetting
import dev.johnoreilly.confetti.work.AvatarType
import dev.johnoreilly.confetti.work.ConferenceSetting
import dev.johnoreilly.confetti.work.PhotoCache
import dev.johnoreilly.confetti.work.RefreshWorker
import dev.johnoreilly.confetti.work.WorkManagerConferenceRefresh
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.workerOf
import org.koin.core.module.dsl.bind
import org.koin.core.module.dsl.singleOf
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.work.WearPhotoCache
import kotlinx.coroutines.flow.map
import org.koin.dsl.module

val appModule = module {
    // Confetti's own composables; WearSduiModule overrides it with Livery's.
    single<WearComponents> { NativeWearComponents }
    singleOf(::PhoneSettingsSync)
    single { PhoneRequests(androidContext()) }
    // The widgets and complications: what they draw, and redrawing them. WearSduiModule adds Livery's.
    single<ConferenceSnapshotSource> { CachedConferenceSnapshotSource(get(), get(), get()) }
    single<SpeakerPhotos> { CoilSpeakerPhotos(get()) }
    single { SurfaceUpdater(androidContext()) }
    workerOf(::WidgetRefreshWorker)
    single<Authentication> {
        val defaultAuthentication = try {
            DefaultAuthentication(get())
        } catch (ise: IllegalStateException) {
            // We wont have firebase when running in Robolectric
            // TODO override just in robolectric
            Authentication.Disabled
        }
        WearAuthentication(
            mobileTokenFlow = get<PhoneSettingsSync>().settingsFlow.map { it.idToken },
            defaultAuthentication = defaultAuthentication,
            coroutineScope = get(),
        )
    }
    single {
        Firebase.auth
    }
    single<FetchPolicy> {
        FetchPolicy.CacheFirst
    }

    single { CredentialManager.create(get()) }

    single<SignInProcess> {
        SignInProcess(
            credentialManager = get(),
            authentication = get(),
            webClientId = androidContext().getString(R.string.default_web_client_id),
            // Sign in with Google creation flow not supported on Wear 5.1
            useSignInWithGoogle = false,
        )
    }

    single<WearPreferencesStore> { WearPreferencesStore(androidContext(), get()) }

    // In place of the shared one: the watch has rules for LTE and for Firebase's logs.
    single<OkHttpClient> {
        val connectivityManager = androidContext().getSystemService(ConnectivityManager::class.java)
        val batteryManager = androidContext().getSystemService(BatteryManager::class.java)
        val preferences = get<WearPreferencesStore>()
        OkHttpClient.Builder()
            .addInterceptor(
                WearNetworkRules(
                    isOnLte = connectivityManager::isOnLte,
                    allowLte = preferences::allowLte,
                    isCharging = batteryManager::isCharging,
                )
            )
            .build()
    }

    single<ImageLoader> {
        ImageLoader.Builder(androidContext())
            .callFactory { get<OkHttpClient>() }
            .crossfade(false)
            .respectCacheHeaders(false)
            .components {
                add(SvgDecoder.Factory())
            }
            .build()
    }

    // The refresh fills the cache of the loader above, which the screens and widgets use.
    single<PhotoCache> { WearPhotoCache(androidContext(), get()) }

    single<AvatarType> {
        { wearPhotoUrl }
    }


    single<WearDataLayerAppHelper> {
        WearDataLayerAppHelper(context = androidContext(), registry = get(), scope = get())
    }

    singleOf(::WorkManagerConferenceRefresh) { bind<ConferenceRefresh>() }
    singleOf(::WearConferenceSetting) { bind<ConferenceSetting>() }
    workerOf(::RefreshWorker)
}
