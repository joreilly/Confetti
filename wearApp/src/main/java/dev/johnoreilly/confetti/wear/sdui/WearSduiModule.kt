package dev.johnoreilly.confetti.wear.sdui

import android.content.Context
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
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
import dev.johnoreilly.confetti.wear.sdui.widget.ConferenceLiveryWidget
import dev.johnoreilly.confetti.wear.sdui.widget.NextSessionWidget
import dev.johnoreilly.confetti.wear.sdui.widget.speakerPhotoImages
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import ee.schimke.livery.widgets.wear.LiveryWearWidget
import ee.schimke.livery.widgets.wear.WearWidgetSlot
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * The Wear app's sdui Koin module, added after the app's own: it overrides the app's
 * `WearComponents` (Confetti's own composables) with the sdui experiment's, as on the phone.
 * Livery draws unless Remote Config's `livery_enabled` is `false`; while it does, the app's `SurfaceUpdater` is replaced with one that redraws
 * Livery's widgets, which [LiveryWidgetComponents] offers in place of the app's own. Livery is
 * built on first use, by whichever needs it first: the slots or a widget.
 */
val wearSduiModule = module {
    single { FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = true) }
    single<LiveryStyling> {
        confettiLiveryStyling(
            androidContext(), liveryHttpClient(get<OkHttpClient>()), get<AnalyticsLogger>(),
            templatesUrl = BuildConfig.TEMPLATES_URL,
            // A refreshed catalog downloads the widgets' templates too, for both containers.
            extraTargets = listOf(wearWidget(WearWidgetSlot.CONTAINER_SMALL), wearWidget(WearWidgetSlot.CONTAINER_LARGE)),
            // Now & Next's speaker photos: the watch's own small crops, as the app's widget draws.
            appImages = speakerPhotoImages(androidContext(), get()),
        )
    }
    single<WearComponents> {
        val tracking = SduiTracking(get())
        WearSduiComponents(
            arms = get<FirebaseSduiArms>(),
            // The native arm's cards report as the phone's do, so the experiment compares both arms.
            native = TrackedNativeWearComponents(tracking, SduiExperiment.NATIVE),
            fellBack = TrackedNativeWearComponents(tracking, SduiExperiment.LIVERY, fellBack = true),
        ) {
            WearLiveryComponents(get(), native = NativeWearComponents, scope = get())
        }
    }
    single<SurfaceUpdater> {
        if (get<FirebaseSduiArms>().liveryEnabled) WithLiveryWidgetsUpdater(androidContext()) else SurfaceUpdater(androidContext())
    }
    single<NextSessionSource> {
        val settings = get<PhoneSettingsSync>()
        BookmarkedNextSession(get(), { settings.conferenceFlow.first().conference }, get())
    }
}

/** What a Glance Wear widget plays, as LiveryWearWidget asks for it: its profile, a baked dark theme, its container. */
private fun wearWidget(container: String) = PlayerCapabilities(
    Surfaces.WEAR_WIDGET, maxRcApiLevel = 7, profiles = setOf(LiveryWearWidget.PROFILE), livePush = false,
    themes = setOf(Target.baked(dark = true)), container = container,
)

/**
 * The app's complications, and Livery's widgets: the next-session widgets and the conference
 * widgets the series' catalogs draw (ConferenceLiveryWidget), in place of the app's own.
 */
private class WithLiveryWidgetsUpdater(context: Context) : SurfaceUpdater(context) {
    override suspend fun updateVariantWidgets(context: Context) {
        NextSessionWidget.updateAll(context)
        ConferenceLiveryWidget.updateAll(context)
    }

    override suspend fun updateNowNext(context: Context) {
        ConferenceLiveryWidget.updateNowNext(context)
    }
}
