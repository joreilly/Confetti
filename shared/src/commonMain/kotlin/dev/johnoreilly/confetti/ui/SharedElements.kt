package dev.johnoreilly.confetti.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.OverlayClip
import androidx.compose.animation.SharedTransitionScope.ResizeMode
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.johnoreilly.confetti.decompose.ConferencePage
import kotlinx.coroutines.flow.first

/** The change from one of a conference's pages to another, which what they share moves through. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Immutable
internal class PageTransition(
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
    /** An item of the page below was found growing into this one. */
    val onGrown: () -> Unit,
)

/**
 * The transition of the page being drawn. Null where nothing is shared: on a platform whose
 * pages slide as its own do ([pagesSlide]), while a gesture moves the page by itself, and in previews.
 */
internal val LocalPageTransition = compositionLocalOf<PageTransition?> { null }

/**
 * On an item of a list that opens [page]: it grows into the page, and the page shrinks back into it.
 * Whoever draws the item, Confetti or a Livery design.
 *
 * Only for the lists. A session's page names its speakers and a speaker's page their sessions, so
 * between those two each would grow into the other at once.
 */
@Composable
internal fun Modifier.growsInto(page: ConferencePage): Modifier =
    sharedWithPage(page, enter = fadeIn(tween(FADE_MS)), exit = fadeOut(tween(FADE_MS)), zIndex = 1f)

/**
 * On [page] itself, which the item of a list [growsInto]. It is behind the item and there from the
 * start to nearly the end, so what is left of the list doesn't show through the two while they fade.
 */
@Composable
internal fun Modifier.grownFromItem(page: ConferencePage): Modifier {
    val transition = LocalPageTransition.current ?: return this
    val state = with(transition.shared) { rememberSharedContentState(page) }
    LaunchedEffect(transition, state) {
        snapshotFlow { state.isMatchFound }.first { it }
        transition.onGrown()
    }
    return sharedWithPage(page, enter = fadeIn(snap()), exit = fadeOut(tween(FADE_MS, delayMillis = FADE_MS)), zIndex = 0f, state)
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedWithPage(
    page: ConferencePage,
    enter: EnterTransition,
    exit: ExitTransition,
    zIndex: Float,
    state: SharedTransitionScope.SharedContentState? = null,
): Modifier {
    val transition = LocalPageTransition.current ?: return this
    val bounds = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(transition.shared) {
        sharedBounds(
            sharedContentState = state ?: rememberSharedContentState(page),
            animatedVisibilityScope = transition.visibility,
            enter = enter,
            exit = exit,
            boundsTransform = { _, _ -> bounds },
            resizeMode = ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(12.dp)),
            zIndexInOverlay = zIndex,
        )
    }
}

/** On each photo of a speaker: it moves from the one in a list, or a session's page, to the one on theirs. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.sharedSpeakerPhoto(speakerId: String): Modifier {
    val transition = LocalPageTransition.current ?: return this
    val bounds = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(transition.shared) {
        sharedElement(
            sharedContentState = rememberSharedContentState("photo-$speakerId"),
            animatedVisibilityScope = transition.visibility,
            boundsTransform = { _, _ -> bounds },
            zIndexInOverlay = 2f, // Over the page and the item it was on.
        )
    }
}

/** How long an item and its page take to fade into each other. */
private const val FADE_MS = 200
