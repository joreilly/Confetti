package dev.johnoreilly.confetti.wear.di

import android.app.Application
import coil3.ImageLoader
import com.google.android.horologist.annotations.ExperimentalHorologistApi
import com.google.android.horologist.datalayer.watch.WearDataLayerAppHelper
import dev.johnoreilly.confetti.account.SignInProcess
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.di.AndroidBindings
import dev.johnoreilly.confetti.di.AndroidGraph
import dev.johnoreilly.confetti.sdui.NextSessionWidgetGraph
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.wear.components.WearComponents
import dev.johnoreilly.confetti.wear.navigation.WearAppViewModel
import dev.johnoreilly.confetti.wear.sdui.WearSduiBindings
import dev.johnoreilly.confetti.wear.settings.PhoneSettingsSync
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshotSource
import dev.johnoreilly.confetti.wear.widget.SpeakerPhotos
import dev.johnoreilly.confetti.wear.widget.SurfaceUpdater
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import dev.zacsweers.metrox.viewmodel.ViewModelGraph
import okhttp3.Call

/** What the watch app takes from its dependency graph, which also serves its widgets and complications. */
@OptIn(ExperimentalHorologistApi::class)
interface WearGraph : AndroidGraph, NextSessionWidgetGraph, ConferenceWidgetGraph, ComplicationGraph, ViewModelGraph {
    val appViewModel: WearAppViewModel.Factory
    val components: WearComponents
    val signInProcess: SignInProcess
    val analyticsLogger: AnalyticsLogger
    val imageLoader: ImageLoader
    val callFactory: Call.Factory
    val surfaceUpdater: SurfaceUpdater
    val phoneSettingsSync: PhoneSettingsSync
    val wearAppHelper: WearDataLayerAppHelper
}

/** The watch app's dependency graph. */
@DependencyGraph(
    AppScope::class,
    bindingContainers = [
        AndroidBindings::class, WearBindings::class, WearViewModelBindings::class,
        WearNetworkBindings::class, WearSduiBindings::class,
    ],
)
interface WearAppGraph : WearGraph {
    @DependencyGraph.Factory
    interface Factory {
        fun create(@Provides application: Application): WearAppGraph
    }
}

/** What reads the conference the watch last cached: the complications and [ConferenceWidgetGraph]. */
interface ConferenceSnapshotGraph {
    val conferenceSnapshots: ConferenceSnapshotSource
}

/** What the conference widgets need from the app's graph. */
interface ConferenceWidgetGraph : ConferenceSnapshotGraph {
    val liveryStyling: LiveryStyling
}

/** What the conference complications need from the app's graph. */
interface ComplicationGraph : ConferenceSnapshotGraph {
    val speakerPhotos: SpeakerPhotos
}
