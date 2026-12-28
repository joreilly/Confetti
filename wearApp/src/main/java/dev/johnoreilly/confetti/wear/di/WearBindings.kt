@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.di

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import androidx.credentials.CredentialManager
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.WearDataLayerRegistry
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.DefaultAuthentication
import dev.johnoreilly.confetti.wear.auth.WearAuthentication
import dev.johnoreilly.confetti.wear.components.wearPhotoUrl
import dev.johnoreilly.confetti.wear.networks.WearNetworkRules
import dev.johnoreilly.confetti.wear.networks.isOnLte
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.settings.WearPreferencesStore
import dev.johnoreilly.confetti.wear.widget.CachedConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.CoilSpeakerPhotos
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.johnoreilly.confetti.wear.work.WearConferenceSetting
import dev.johnoreilly.confetti.work.AvatarType
import dev.johnoreilly.confetti.work.ConferenceSetting
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient

/** What only the watch app has: its sign-in, its phone, and what its widgets and complications draw. */
@BindingContainer
object WearBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun conferenceSnapshots(
        repository: ConfettiRepository,
        settings: PhoneSettingsSync,
        authentication: Authentication,
    ): ConferenceSnapshotSource = CachedConferenceSnapshotSource(repository, settings, authentication)

    @Provides
    @SingleIn(AppScope::class)
    fun speakerPhotos(imageLoader: ImageLoader): SpeakerPhotos = CoilSpeakerPhotos(imageLoader)

    @Provides
    @SingleIn(AppScope::class)
    fun authentication(phoneSettingsSync: PhoneSettingsSync, coroutineScope: CoroutineScope): Authentication {
        val defaultAuthentication = try {
            DefaultAuthentication(coroutineScope)
        } catch (ise: IllegalStateException) {
            // We wont have firebase when running in Robolectric
            // TODO override just in robolectric
            Authentication.Disabled
        }
        return WearAuthentication(
            mobileTokenFlow = phoneSettingsSync.settingsFlow.map { it.idToken },
            defaultAuthentication = defaultAuthentication,
            coroutineScope = coroutineScope,
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    fun signInProcess(context: Context, authentication: Authentication): SignInProcess = SignInProcess(
        credentialManager = CredentialManager.create(context),
        authentication = authentication,
        webClientId = context.getString(R.string.default_web_client_id),
        // Sign in with Google creation flow not supported on Wear 5.1
        useSignInWithGoogle = false,
    )

    @Provides
    @SingleIn(AppScope::class)
    fun wearDataLayerAppHelper(
        context: Context,
        registry: WearDataLayerRegistry,
        coroutineScope: CoroutineScope,
    ): WearDataLayerAppHelper = WearDataLayerAppHelper(context = context, registry = registry, scope = coroutineScope)

    @Provides
    fun conferenceSetting(setting: WearConferenceSetting): ConferenceSetting = setting

    @Provides
    fun avatarType(): AvatarType = { wearPhotoUrl }
}

/** The app's one [OkHttpClient], with the watch's rules for LTE and for Firebase's logs. */
@BindingContainer
object WearNetworkBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun okHttpClient(context: Context, preferences: WearPreferencesStore): OkHttpClient {
        val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
        val batteryManager = context.getSystemService(BatteryManager::class.java)
        return OkHttpClient.Builder()
            .addInterceptor(
                WearNetworkRules(
                    isOnLte = connectivityManager::isOnLte,
                    allowLte = preferences::allowLte,
                    isCharging = batteryManager::isCharging,
                )
            )
            .build()
    }

    @Provides
    @SingleIn(AppScope::class)
    fun imageLoader(context: Context, client: Lazy<OkHttpClient>): ImageLoader = ImageLoader.Builder(context)
        .crossfade(false)
        .components {
            add(OkHttpNetworkFetcherFactory(callFactory = { client.value }))
            add(SvgDecoder.Factory())
        }
        .build()
}
