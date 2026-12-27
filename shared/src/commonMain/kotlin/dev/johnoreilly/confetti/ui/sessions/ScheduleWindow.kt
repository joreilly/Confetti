package dev.johnoreilly.confetti.ui.sessions

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

// How far beyond the screen the grid is composed, so a card is there before it scrolls in.
private val WindowMargin = 120.dp

// The window moves in steps, so the grid isn't composed again for every pixel scrolled.
private val WindowStep = 40.dp

/**
 * The part of the schedule grid to compose: what is on screen and [WindowMargin] around it, in the
 * zoomed grid's own coordinates. A large conference has hundreds of sessions in a day, and composing
 * them all can take more memory than an app may use.
 *
 * [content] is the whole grid's size, not zoomed.
 */
@Composable
internal fun rememberScheduleWindow(
    zoom: ScheduleZoom,
    horizontal: ScrollState,
    vertical: ScrollState,
    content: DpSize,
): State<DpRect> {
    val density = LocalDensity.current
    // Until the grid is first measured, its part of the screen is taken to be all of it.
    val screen = LocalWindowInfo.current.containerSize
    return remember(zoom, horizontal, vertical, screen, content, density) {
        derivedStateOf {
            // A pinch scrolls the grid only once it is measured, so go where it is about to.
            val pinched = if (zoom.zooming) zoom.scroll else null
            val x = with(density) { (pinched?.x ?: horizontal.value.toFloat()).toDp() }
            val y = with(density) { (pinched?.y ?: vertical.value.toFloat()).toDp() }
            val width = with(density) { (horizontal.viewportSize.takeIf { it > 0 } ?: screen.width).toDp() }
            val height = with(density) { (vertical.viewportSize.takeIf { it > 0 } ?: screen.height).toDp() }
            val columns = window(x, width, content.width * zoom.columns)
            val rows = window(y, height, content.height * zoom.rows)
            DpRect(left = columns.start, top = rows.start, right = columns.endInclusive, bottom = rows.endInclusive)
        }
    }
}

private fun window(scroll: Dp, viewport: Dp, content: Dp): ClosedRange<Dp> {
    val start = scroll.coerceIn(0.dp, (content - viewport).coerceAtLeast(0.dp))
    return WindowStep * floor((start - WindowMargin) / WindowStep)..
        WindowStep * ceil((start + viewport + WindowMargin) / WindowStep)
}

/** Whether any of the box at [x], [y] is inside. */
internal fun DpRect.shows(x: Dp, y: Dp, width: Dp, height: Dp): Boolean =
    x < right && x + width > left && y < bottom && y + height > top
