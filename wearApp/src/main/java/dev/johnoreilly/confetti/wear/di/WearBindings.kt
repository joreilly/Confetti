@file:OptIn(ExperimentalHorologistApi::class)

package dev.johnoreilly.confetti.wear.di

import android.content.Context
import android.net.ConnectivityManager
import androidx.credentials.CredentialManager
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.data.WearDataLayerRegistry
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import com.google.android.horologist.networks.battery.BatteryStatusMonitor
import com.google.android.horologist.networks.data.DataRequestRepository
import com.google.android.horologist.networks.data.InMemoryDataRequestRepository
import com.google.android.horologist.networks.data.RequestType
import com.google.android.horologist.networks.highbandwidth.HighBandwidthNetworkMediator
import com.google.android.horologist.networks.highbandwidth.StandardHighBandwidthNetworkMediator
import com.google.android.horologist.networks.logging.NetworkStatusLogger
import com.google.android.horologist.networks.okhttp.NetworkAwareCallFactory
import com.google.android.horologist.networks.okhttp.NetworkSelectingCallFactory
import com.google.android.horologist.networks.request.NetworkRequester
import com.google.android.horologist.networks.request.NetworkRequesterImpl
import com.google.android.horologist.networks.rules.NetworkingRules
import com.google.android.horologist.networks.rules.NetworkingRulesEngine
import com.google.android.horologist.networks.status.NetworkRepository
import com.google.android.horologist.networks.status.NetworkRepositoryImpl
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.auth.DefaultAuthentication
import dev.johnoreilly.confetti.presentation.ConferencesViewModel
import dev.johnoreilly.confetti.presentation.SessionDetailsViewModel
import dev.johnoreilly.confetti.presentation.SpeakerDetailsViewModel
import dev.johnoreilly.confetti.wear.auth.WearAuthentication
import dev.johnoreilly.confetti.wear.components.wearPhotoUrl
import dev.johnoreilly.confetti.wear.networks.WearNetworkingRules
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
import dev.zacsweers.metro.Binds
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import okhttp3.Call
import okhttp3.OkHttpClient
import kotlin.time.Duration.Companion.seconds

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

/** The shared interface's ViewModels that the watch's screens use too. */
@BindingContainer
interface WearViewModelBindings {
    @Binds
    @IntoMap
    @ManualViewModelAssistedFactoryKey(ConferencesViewModel.Factory::class)
    val ConferencesViewModel.Factory.bind: ManualViewModelAssistedFactory

    @Binds
    @IntoMap
    @ManualViewModelAssistedFactoryKey(SessionDetailsViewModel.Factory::class)
    val SessionDetailsViewModel.Factory.bind: ManualViewModelAssistedFactory

    @Binds
    @IntoMap
    @ManualViewModelAssistedFactoryKey(SpeakerDetailsViewModel.Factory::class)
    val SpeakerDetailsViewModel.Factory.bind: ManualViewModelAssistedFactory
}

/** Requests over the network the watch's rules choose for each kind of them, counting what they use. */
@BindingContainer
object WearNetworkBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun networkingRules(
        context: Context,
        wearPreferences: WearPreferencesStore,
        coroutineScope: CoroutineScope,
    ): NetworkingRules = WearNetworkingRules(
        batteryStatusMonitor = BatteryStatusMonitor(context),
        wearPreferences = wearPreferences,
        coroutineScope = coroutineScope,
    )

    @Provides
    fun networkStatusLogger(): NetworkStatusLogger = NetworkStatusLogger.Logging

    @Provides
    @SingleIn(AppScope::class)
    fun networkRequester(context: Context): NetworkRequester = NetworkRequesterImpl(
        connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    )

    @Provides
    @SingleIn(AppScope::class)
    fun highBandwidthNetworkMediator(
        logger: NetworkStatusLogger,
        networkRequester: NetworkRequester,
        coroutineScope: CoroutineScope,
    ): HighBandwidthNetworkMediator = StandardHighBandwidthNetworkMediator(
        logger = logger,
        networkRequester = networkRequester,
        coroutineScope = coroutineScope,
        delayToRelease = 3.seconds,
    )

    @Provides
    @SingleIn(AppScope::class)
    fun networkRepository(context: Context, coroutineScope: CoroutineScope): NetworkRepository =
        NetworkRepositoryImpl.fromContext(application = context, coroutineScope = coroutineScope)

    @Provides
    @SingleIn(AppScope::class)
    fun networkingRulesEngine(
        networkRepository: NetworkRepository,
        logger: NetworkStatusLogger,
        networkingRules: NetworkingRules,
    ): NetworkingRulesEngine = NetworkingRulesEngine(
        networkRepository = networkRepository,
        logger = logger,
        networkingRules = networkingRules,
    )

    @Provides
    @SingleIn(AppScope::class)
    fun dataRequestRepository(): DataRequestRepository = InMemoryDataRequestRepository()

    @Provides
    @SingleIn(AppScope::class)
    fun callFactory(
        networkingRulesEngine: NetworkingRulesEngine,
        highBandwidthNetworkMediator: HighBandwidthNetworkMediator,
        networkRepository: NetworkRepository,
        dataRequestRepository: DataRequestRepository,
        rootClient: OkHttpClient,
        coroutineScope: CoroutineScope,
        logger: NetworkStatusLogger,
    ): Call.Factory = NetworkSelectingCallFactory(
        networkingRulesEngine = networkingRulesEngine,
        highBandwidthNetworkMediator = highBandwidthNetworkMediator,
        networkRepository = networkRepository,
        dataRequestRepository = dataRequestRepository,
        rootClient = rootClient,
        coroutineScope = coroutineScope,
        timeout = 3.seconds,
        logger = logger,
    )

    @Provides
    @Named("API")
    fun apiCallFactory(callFactory: Call.Factory): Call.Factory = NetworkAwareCallFactory(
        delegate = callFactory,
        defaultRequestType = RequestType.ApiRequest,
    )

    @Provides
    @SingleIn(AppScope::class)
    fun imageLoader(context: Context, callFactory: Lazy<Call.Factory>): ImageLoader = ImageLoader.Builder(context)
        .crossfade(false)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        NetworkAwareCallFactory(
                            delegate = callFactory.value,
                            defaultRequestType = RequestType.ImageRequest,
                        )
                    }
                )
            )
            add(SvgDecoder.Factory())
        }
        .build()
}
