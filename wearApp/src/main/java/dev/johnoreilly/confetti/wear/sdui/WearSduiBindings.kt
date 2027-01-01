package dev.johnoreilly.confetti.wear.sdui

import android.content.Context
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.livery.BookmarkedNextSession
import dev.johnoreilly.confetti.livery.BuildConfig
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.SduiTracking
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provider
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient

/**
 * The Wear app's sdui bindings: its `WearComponents` are the sdui experiment's rather than
 * Confetti's own composables, as on the phone. Remote Config only selects in-app components.
 */
@BindingContainer(includes = [WearLiveryBindings::class])
object WearSduiBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun wearComponents(
        analytics: AnalyticsLogger,
        arms: FirebaseSduiArms,
        liveryStyling: Provider<LiveryStyling>,
        coroutineScope: CoroutineScope,
    ): WearComponents {
        val tracking = SduiTracking(analytics)
        return WearSduiComponents(
            arms = arms,
            // The native arm's cards report as the phone's do, so the experiment compares both arms.
            native = TrackedNativeWearComponents(tracking, SduiExperiment.NATIVE),
            fellBack = TrackedNativeWearComponents(tracking, SduiExperiment.LIVERY, fellBack = true),
        ) {
            WearLiveryComponents(liveryStyling(), native = NativeWearComponents, scope = coroutineScope)
        }
    }
}

/** Livery's catalogs, as the app and its widgets draw them. Widgets always use the bundled or refreshed ones. */
@BindingContainer
object WearLiveryBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun sduiArms(): FirebaseSduiArms =
        FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = true)

    @Provides
    @SingleIn(AppScope::class)
    fun liveryStyling(
        context: Context,
        client: OkHttpClient,
        analytics: AnalyticsLogger,
        photos: SpeakerPhotos,
    ): LiveryStyling = confettiLiveryStyling(
        context, liveryHttpClient(client), analytics,
        templatesUrl = BuildConfig.TEMPLATES_URL,
        // A refreshed catalog downloads the widgets' templates too, for both containers.
        extraTargets = listOf(wearWidget(WearWidgetSlot.CONTAINER_SMALL), wearWidget(WearWidgetSlot.CONTAINER_LARGE)),
        // Now & Next uses the same small circular crops as the watch complications.
        appImages = speakerPhotoImages(context, photos),
    )

    @Provides
    @SingleIn(AppScope::class)
    fun nextSession(
        repository: ConfettiRepository,
        settings: PhoneSettingsSync,
        authentication: Authentication,
    ): NextSessionSource =
        BookmarkedNextSession(repository, { settings.conferenceFlow.first().conference }, authentication)
}

/** What a Glance Wear widget plays, as LiveryWearWidget asks for it: its profile, a baked dark theme, its container. */
private fun wearWidget(container: String) = PlayerCapabilities(
    Surfaces.WEAR_WIDGET, maxRcApiLevel = 7, profiles = setOf(LiveryWearWidget.PROFILE), livePush = false,
    themes = setOf(Target.baked(dark = true)), container = container,
)
