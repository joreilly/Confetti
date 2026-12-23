@file:OptIn(ExperimentalLayoutApi::class, ExperimentalWearFoundationApi::class)

package dev.johnoreilly.confetti.wear.components

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.ExperimentalWearFoundationApi
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LocalContentColor
import androidx.wear.compose.material3.LocalTextStyle
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.PlaceholderState
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToReveal
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import androidx.wear.compose.material3.placeholder
import androidx.wear.compose.material3.placeholderShimmer
import androidx.wear.compose.material3.rememberPlaceholderState
import androidx.wear.compose.material3.rememberRevealState
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.isBreak
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.livery.SlotTracker
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toJavaLocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A session in a list: [conference]'s design where [components] has one (Livery's designs,
 * where Remote Config turns Livery on), Confetti's own card otherwise. A placeholder (no session yet) is always
 * Confetti's, with its shimmer.
 */
context(components: WearComponents)
@Composable
fun SessionCard(
    conference: String?,
    session: SessionDetails?,
    sessionSelected: (sessionId: String) -> Unit,
    currentTime: LocalDateTime?,
    isBookmarked: Boolean,
    addBookmark: ((sessionId: String) -> Unit)?,
    removeBookmark: ((sessionId: String) -> Unit)?,
    modifier: Modifier = Modifier,
    timeDisplay: @Composable () -> Unit = {
        if (session != null && currentTime != null) {
            SessionTime(session, currentTime)
        }
    },
    placeholderState: PlaceholderState = rememberPlaceholderState(false),
    transformation: SurfaceTransformation? = null,
) {
    // Confetti's own card, its open and bookmark taps reported through the tracker it's drawn with.
    // Inside a Livery slot (its fallback), the slot has already laid out and transformed the item.
    val native = @Composable { tracker: SlotTracker ->
        val inSlot = LocalSlotAppliesItemTransformation.current
        NativeSessionCard(
            session,
            { id -> tracker.action(SessionContract.open); sessionSelected(id) },
            currentTime, isBookmarked,
            addBookmark?.let { add -> { id: String -> tracker.action(SessionContract.bookmark); add(id) } },
            removeBookmark?.let { remove -> { id: String -> tracker.action(SessionContract.bookmark); remove(id) } },
            if (inSlot) Modifier.fillMaxWidth() else modifier, timeDisplay, placeholderState,
            transformation.takeUnless { inSlot },
        )
    }
    if (session == null || conference == null || session.isBreak()) return native(SlotTracker.None)
    components.SessionCard(
        conference = conference,
        session = session,
        currentTime = currentTime,
        isBookmarked = isBookmarked,
        onOpen = { sessionSelected(session.id) },
        onToggleBookmark = if (addBookmark != null && removeBookmark != null) {
            { if (isBookmarked) removeBookmark(session.id) else addBookmark(session.id) }
        } else {
            null
        },
        modifier = modifier,
        transformation = transformation,
        native = native,
    )
}

/** Confetti's own session card: a title card, swiped to reveal the bookmark. */
@Composable
private fun NativeSessionCard(
    session: SessionDetails?,
    sessionSelected: (sessionId: String) -> Unit,
    currentTime: LocalDateTime?,
    isBookmarked: Boolean,
    addBookmark: ((sessionId: String) -> Unit)?,
    removeBookmark: ((sessionId: String) -> Unit)?,
    modifier: Modifier,
    timeDisplay: @Composable () -> Unit,
    placeholderState: PlaceholderState,
    transformation: SurfaceTransformation?,
) {
    val coroutineScope = rememberCoroutineScope()
    val revealState = rememberRevealState()

    if (session?.isBreak() == true) {
        Text(session.title, modifier = modifier)
    } else {
        val sessionCard = @Composable {
            SessionCardContent(
                modifier = modifier,
                sessionSelected = sessionSelected,
                session = session,
                placeholderState = placeholderState,
                timeDisplay = timeDisplay,
                transformation = transformation,
            )
        }

        if (session == null || addBookmark == null || removeBookmark == null) {
            sessionCard()
        } else {
            SwipeToReveal(
                modifier = modifier,
                revealState = revealState,
                primaryAction = {
                    PrimaryActionButton(
                        onClick = {
                            if (session != null) {
                                if (isBookmarked) removeBookmark(session.id) else addBookmark(session.id)
                            }
                        },
                        icon = {
                            Icon(
                                if (isBookmarked) Icons.Default.BookmarkAdded else Icons.Default.BookmarkBorder,
                                contentDescription = if (isBookmarked) "Remove Bookmark" else "Bookmark"
                            )
                        },
                        text = { Text(if (isBookmarked) "Unbookmark" else "Bookmark") },
                    )
                },
                onSwipePrimaryAction = {
                    if (session != null) {
                        if (isBookmarked) removeBookmark(session.id) else addBookmark(session.id)
                    }
                }
            ) {
                sessionCard()
            }
        }
    }
}

@Composable
private fun SessionCardContent(
    modifier: Modifier = Modifier,
    sessionSelected: (sessionId: String) -> Unit,
    session: SessionDetails?,
    placeholderState: PlaceholderState,
    timeDisplay: @Composable () -> Unit,
    transformation: SurfaceTransformation? = null,
) {
    val loading = stringResource(R.string.loading)
    TitleCard(
        modifier = modifier
            .fillMaxWidth()
            // Nothing to open yet: a screen reader hears that it is loading, not an unnamed button.
            .then(if (session == null) Modifier.clearAndSetSemantics { contentDescription = loading } else Modifier)
            .placeholderShimmer(placeholderState),
        transformation = transformation,
        onClick = {
            if (session != null) {
                sessionSelected(session.id)
            }
        },
        title = {
            Text(
                text = session?.title.orEmpty(),
                // TitleCard's slot already applies titleMedium; we don't override it.
                // Claiming onSurface explicitly just keeps the hierarchy consistent
                // with the `onSurfaceVariant` secondary lines below.
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .placeholder(placeholderState)
            )
        },
    ) {
        if (session?.speakers?.isNotEmpty() ?: true) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    session?.speakers.orEmpty().joinToString(", ") { it.sessionSpeakerDetails.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .placeholder(placeholderState)
                )
            }
            Spacer(modifier = Modifier.size(4.dp))
        }
        Row {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                LocalTextStyle provides MaterialTheme.typography.labelMedium,
            ) {
                Text(
                    session?.room?.name.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .weight(1f)
                        .placeholder(placeholderState)
                )

                timeDisplay()
            }
        }
    }
}

@Composable
fun SessionTime(
    session: SessionDetails,
    currentTime: LocalDateTime
) {
    val timeFormatted = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    if (currentTime in session.startsAt..session.endsAt) {
        Text(stringResource(id = R.string.now), color = MaterialTheme.colorScheme.error)
    } else {
        Text(timeFormatted.format(session.startsAt.toJavaLocalDateTime()))
    }
}


