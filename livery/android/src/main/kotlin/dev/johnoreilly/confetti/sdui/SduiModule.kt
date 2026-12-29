package dev.johnoreilly.confetti.sdui

import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.livery.BookmarkedNextSession
import dev.johnoreilly.confetti.livery.BuildConfig
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.NextSessionSource
import dev.johnoreilly.confetti.livery.confettiComponents
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import ee.schimke.livery.client.PlacementAnswer
import ee.schimke.livery.client.PlacementServer
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/**
 * The phone app's sdui Koin module, added after the app's own: it overrides shared's
 * `ConferenceComponents` binding (Confetti's own composables) with the sdui experiment's, built
 * from the app's Context, OkHttpClient and AnalyticsLogger. Livery draws unless Remote Config's
 * `livery_enabled` is `false`; then every conference draws Confetti's own composables and Livery
 * is never built. Its settings are this module's own (BuildConfig), not the app's.
 */
val sduiModule = module {
    single { FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = true) }
    single<NextSessionSource> {
        val settings = get<AppSettings>()
        BookmarkedNextSession(get(), settings::getConference, get())
    }
    single<LiveryStyling> {
        confettiLiveryStyling(
            androidContext(), liveryHttpClient(get()), get(), BuildConfig.TEMPLATES_URL,
            extraTargets = listOf(launcherCapabilities),
            placementServer = placementServer { get() },
        )
    }
    single<ConferenceComponents> {
        confettiComponents(
            context = androidContext(),
            okHttp = get(),
            analytics = get(),
            templatesUrl = BuildConfig.TEMPLATES_URL,
            arms = get<FirebaseSduiArms>(),
            publishedStyling = { get<LiveryStyling>() },
            pullRequestTemplatesUrl = BuildConfig.PULL_REQUEST_TEMPLATES_URL,
            placementServer = placementServer { get() },
        )
    }
}

/** Asks Confetti's own server. [repository] is found when a card is first asked for, not before. */
private fun placementServer(repository: () -> ConfettiRepository): (conference: String) -> PlacementServer = { conference ->
    PlacementServer { ask ->
        repository().placementCard(conference, ask.placement, ask.params["session"])?.let {
            PlacementAnswer(it.id, it.kind, Json.parseToJsonElement(it.value).jsonObject, it.revision.toLong())
        }
    }
}

val launcherCapabilities = PlayerCapabilities(
    Surfaces.LAUNCHER_WIDGET, 7, setOf("widgets"), livePush = false, maxBytes = 500_000,
)
