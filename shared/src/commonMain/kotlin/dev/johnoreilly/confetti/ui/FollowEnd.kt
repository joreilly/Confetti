package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import kotlinx.coroutines.flow.first
import kotlin.math.exp

/**
 * Keeps a list scrolled to its end as it grows, until the user scrolls up to read; scrolling back
 * to the end, or [follow], resumes it.
 *
 * It reacts to the laid-out list rather than to new content: a streamed answer's Markdown is
 * parsed in the background, so it grows some time after its text changed. And it glides, since
 * text arrives in chunks and jumping to the end for each one looks like stutter.
 *
 * Put [nestedScroll] on the list.
 */
internal class FollowEndState(private val listState: LazyListState) {
    private var following by mutableStateOf(true)

    /** Sees only the user's own scrolling, not [followEnd]'s. */
    val nestedScroll = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y > 0 && listState.canScrollBackward) {
                following = false
            }
            return Offset.Zero
        }
    }

    fun follow() {
        following = true
    }

    suspend fun resumeAtEnd() {
        snapshotFlow { !listState.isScrollInProgress && !listState.canScrollForward }
            .collect { atEnd -> if (atEnd) following = true }
    }

    suspend fun followEnd() {
        var lastFrame = 0L
        while (true) {
            // Not while the user's finger or fling is moving the list.
            snapshotFlow { following && listState.canScrollForward && !listState.isScrollInProgress }.first { it }
            val frame = withFrameNanos { it }
            val elapsedMs = ((frame - lastFrame) / 1_000_000f).coerceIn(1f, MAX_FRAME_MS)
            lastFrame = frame
            // The user may have taken over since: wait again.
            if (!following || listState.isScrollInProgress) continue
            val step = listState.distanceToEnd() * (1 - exp(-elapsedMs / GLIDE_MS))
            listState.dispatchRawDelta(step.coerceAtLeast(1f))
        }
    }

    private fun LazyListState.distanceToEnd(): Float {
        val info = layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return 0f
        val end = info.viewportEndOffset - info.afterContentPadding
        // Items below the screen aren't measured: count each as a screenful.
        val below = (info.totalItemsCount - 1 - last.index) * (end - info.viewportStartOffset)
        return (last.offset + last.size - end + below).toFloat()
    }

    private companion object {
        /** The time in which the distance left shrinks to about a third. */
        const val GLIDE_MS = 120f
        const val MAX_FRAME_MS = 32f
    }
}

@Composable
internal fun rememberFollowEndState(listState: LazyListState): FollowEndState {
    val state = remember(listState) { FollowEndState(listState) }
    LaunchedEffect(state) { state.followEnd() }
    LaunchedEffect(state) { state.resumeAtEnd() }
    return state
}
