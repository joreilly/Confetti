package dev.johnoreilly.confetti.sdui

import android.content.Context
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.auth.Authentication
import dev.johnoreilly.confetti.di.graphOwner
import dev.johnoreilly.confetti.livery.BookmarkedNextSession
import dev.johnoreilly.confetti.livery.BuildConfig
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.confettiComponents
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provider
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import ee.schimke.livery.client.PlacementAnswer
import ee.schimke.livery.client.PlacementServer
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient

/**
 * The phone app's sdui bindings: its `ConferenceComponents` are the sdui experiment's rather than
 * Confetti's own composables, built from the app's Context, OkHttpClient and AnalyticsLogger. Livery
 * draws unless Remote Config's `livery_enabled` is `false`; then every conference draws Confetti's
 * own composables and Livery is never built. Its settings are this module's own (BuildConfig), not
 * the app's.
 */
@BindingContainer
object SduiBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun sduiArms(): FirebaseSduiArms =
        FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = true)

    @Provides
    @SingleIn(AppScope::class)
    fun nextSession(
        repository: ConfettiRepository,
        settings: AppSettings,
        authentication: Authentication,
    ): NextSessionSource = BookmarkedNextSession(repository, settings::getConference, authentication)

    @Provides
    @SingleIn(AppScope::class)
    fun liveryStyling(
        context: Context,
        client: OkHttpClient,
        analytics: AnalyticsLogger,
        repository: Provider<ConfettiRepository>,
    ): LiveryStyling =
        confettiLiveryStyling(
            context, liveryHttpClient(client), analytics, BuildConfig.TEMPLATES_URL,
            extraTargets = listOf(launcherCapabilities),
            placementServer = placementServer(repository),
        )

    @Provides
    @SingleIn(AppScope::class)
    fun conferenceComponents(
        context: Context,
        client: OkHttpClient,
        analytics: AnalyticsLogger,
        arms: FirebaseSduiArms,
        liveryStyling: Provider<LiveryStyling>,
        repository: Provider<ConfettiRepository>,
    ): ConferenceComponents = confettiComponents(
        context = context,
        okHttp = client,
        analytics = analytics,
        templatesUrl = BuildConfig.TEMPLATES_URL,
        arms = arms,
        publishedStyling = { liveryStyling() },
        pullRequestTemplatesUrl = BuildConfig.PULL_REQUEST_TEMPLATES_URL,
        placementServer = placementServer(repository),
    )
}

/** Asks Confetti's own server. [repository] is made when a card is first asked for, not before. */
private fun placementServer(repository: Provider<ConfettiRepository>): (conference: String) -> PlacementServer = { conference ->
    PlacementServer { ask ->
        repository().placementCard(conference, ask.placement, ask.params["session"])?.let {
            PlacementAnswer(it.id, it.kind, Json.parseToJsonElement(it.value).jsonObject, it.revision.toLong())
        }
    }
}

/** What a widget that draws the user's next session needs from its app's graph. */
interface NextSessionWidgetGraph {
    val liveryStyling: LiveryStyling
    val nextSession: NextSessionSource

    /** The application of an app with this graph. */
    interface Owner {
        val graph: NextSessionWidgetGraph
    }
}

val Context.nextSessionWidgetGraph: NextSessionWidgetGraph get() = graphOwner<NextSessionWidgetGraph.Owner>().graph

/** What the phone's launcher widget needs from the app's graph. */
interface LauncherWidgetGraph : NextSessionWidgetGraph {
    val sduiArms: FirebaseSduiArms

    /** The application of an app with this graph. */
    interface Owner : NextSessionWidgetGraph.Owner {
        override val graph: LauncherWidgetGraph
    }
}

val Context.launcherWidgetGraph: LauncherWidgetGraph get() = graphOwner<LauncherWidgetGraph.Owner>().graph

val launcherCapabilities = PlayerCapabilities(
    Surfaces.LAUNCHER_WIDGET, 7, setOf("widgets"), livePush = false, maxBytes = 500_000,
)
