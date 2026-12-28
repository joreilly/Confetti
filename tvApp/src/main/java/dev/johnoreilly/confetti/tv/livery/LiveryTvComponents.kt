package dev.johnoreilly.confetti.tv.livery

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.livery.BuildConfig
import dev.johnoreilly.confetti.livery.FirebaseSduiArms
import dev.johnoreilly.confetti.livery.SessionCard
import dev.johnoreilly.confetti.livery.SessionSpeaker
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.tv.TvSession
import dev.johnoreilly.confetti.tv.ui.NativeTvComponents
import dev.johnoreilly.confetti.tv.ui.TvComponents
import dev.johnoreilly.confetti.tv.ui.timeRange
import dev.johnoreilly.confetti.ui.livery.ConferenceSlot
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.LocalSlotsDark
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import okhttp3.OkHttpClient

/**
 * The display's session cards in each conference's Livery designs (`confetti/session@1`): a
 * design tagged `device=tv` where the series has one, else the series' own session card. Where the
 * conference has neither, the TV's own card draws. The TV has no session page or bookmarks, so a
 * card's actions do nothing, and it sends `bookmarkable = false` so the designs hide their button.
 */
class LiveryTvComponents(private val styling: LiveryStyling) : TvComponents {
    @Composable
    override fun SessionCard(
        conference: String,
        session: TvSession,
        live: Boolean,
        modifier: Modifier,
        native: @Composable () -> Unit,
    ) {
        // The TV's theme is tv-material3's dark one, not a phone MaterialTheme: take the series' dark pack.
        CompositionLocalProvider(LocalSlotsDark provides true) {
            ConferenceSlot(
                styling = styling,
                conference = conference,
                data = session.toSessionCard(live),
                modifier = modifier,
                identity = session.id,
                specific = TV,
            ) { _ -> native() }
        }
    }

    private companion object {
        /** A TV's designs: tagged for the device, beside their series. */
        val TV = listOf(mapOf("device" to "tv"))
    }
}

/** A TV session as the session contract's card. */
fun TvSession.toSessionCard(live: Boolean) = SessionCard(
    title = title,
    speakers = speakers.joinToString { it.name }.takeIf { it.isNotEmpty() },
    room = room,
    time = timeRange(),
    live = live,
    // The TV data has no speaker ids; the TV opens nothing, so the names are enough to show.
    speakerList = speakers.mapIndexed { i, speaker -> SessionSpeaker(id = "speaker-${i + 1}", name = speaker.name, photoUrl = speaker.photoUrl) },
    // A display has no bookmarks: the designs hide their bookmark button.
    bookmarkable = false,
)

/**
 * The TV's session cards. Livery draws only once Remote Config's `livery_enabled` is `true` (read
 * once, at launch); until then the TV draws its own cards and Livery is never built.
 * `-Pconfetti.livery.arm=native|livery` pins it for QA.
 */
@BindingContainer
object TvLiveryBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun tvComponents(context: Context, client: OkHttpClient, analytics: AnalyticsLogger): TvComponents {
        val arms = FirebaseSduiArms(forced = BuildConfig.FORCED_ARM.ifEmpty { null }, enabledByDefault = false)
        if (!arms.liveryEnabled) return NativeTvComponents
        return LiveryTvComponents(
            confettiLiveryStyling(
                context, liveryHttpClient(client), analytics,
                templatesUrl = BuildConfig.TEMPLATES_URL,
            ),
        )
    }
}
