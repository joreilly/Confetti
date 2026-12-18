package dev.johnoreilly.confetti.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.johnoreilly.confetti.tv.TvSession

/**
 * What draws the display's session cards: the TV's own ([NativeTvComponents]), or the conference's
 * Livery designs where Remote Config turns Livery on (see `LiveryTvComponents`).
 */
interface TvComponents {
    /**
     * [session] in [conference]'s design, or [native] (the TV's own card) where it has none.
     * [live]: it's on now.
     */
    @Composable
    fun SessionCard(
        conference: String,
        session: TvSession,
        live: Boolean,
        modifier: Modifier,
        native: @Composable () -> Unit,
    )
}

/** The TV's own cards: what draws while Livery is off, and in previews. */
object NativeTvComponents : TvComponents {
    @Composable
    override fun SessionCard(
        conference: String,
        session: TvSession,
        live: Boolean,
        modifier: Modifier,
        native: @Composable () -> Unit,
    ) = native()
}

val LocalTvComponents = staticCompositionLocalOf<TvComponents> { NativeTvComponents }

/** A session's times as a card shows them, e.g. `10:30 – 11:10`. */
internal fun TvSession.timeRange(): String = "${formatTime(startsAt)} – ${formatTime(endsAt)}"

