package dev.johnoreilly.confetti.ui.sessions

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val ColumnZooms = 0.4f..2f
private val RowZooms = 0.5f..3f

// Fingers closer together than this along an axis count as this far apart: a ratio of small spans jumps about.
private val MinSpan = 32.dp

// An axis zooms when the fingers' span along it is at least this much of the other's (30 degrees).
private const val AXIS_SHARE = 0.577f

/**
 * How far the schedule grid is zoomed: its room columns' width and its time rows' height, each on
 * its own. Text keeps its size; a larger card shows more of its session.
 */
@Stable
internal class ScheduleZoom(columns: Float = 1f, rows: Float = 1f) {
    var columns by mutableFloatStateOf(columns)
        private set
    var rows by mutableFloatStateOf(rows)
        private set

    /** Whether fingers are on the grid, zooming it. */
    var zooming by mutableStateOf(false)
        internal set

    /** Where a pinch wants the grid scrolled, in pixels, so what is under the fingers stays there. */
    var scroll by mutableStateOf<Offset?>(null)
        private set

    fun zoomTo(columns: Float, rows: Float) {
        this.columns = columns.coerceIn(ColumnZooms)
        this.rows = rows.coerceIn(RowZooms)
    }

    fun scrollTo(offset: Offset) {
        scroll = offset
    }

    companion object {
        val Saver = listSaver<ScheduleZoom, Float>({ listOf(it.columns, it.rows) }, { ScheduleZoom(it[0], it[1]) })
    }
}

@Composable
internal fun rememberScheduleZoom(): ScheduleZoom = rememberSaveable(saver = ScheduleZoom.Saver) { ScheduleZoom() }

/**
 * Two fingers zoom the grid: side by side, the room columns; one above the other, the time rows;
 * at a slant, both. One finger still scrolls. The grid's scrolling part starts [left] and [top] in.
 */
internal fun Modifier.scheduleZoom(
    zoom: ScheduleZoom,
    horizontal: ScrollState,
    vertical: ScrollState,
    left: Dp,
    top: Dp,
): Modifier = pointerInput(zoom, horizontal, vertical, left, top) {
    val origin = Offset(left.toPx(), top.toPx())
    val minSpan = MinSpan.toPx()
    awaitEachGesture {
        // Ahead of the grid's scrolling, the pager and the cards, which must not act on a pinch too.
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var pinch: Pinch? = null
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.size >= 2) {
                    val (a, b) = pressed
                    val ids = a.id to b.id
                    val span = Offset(abs(a.position.x - b.position.x), abs(a.position.y - b.position.y))
                    val focus = (a.position + b.position) / 2f - origin
                    val current = pinch?.takeIf { it.fingers == ids } ?: Pinch(
                        fingers = ids,
                        span = span,
                        columns = zoom.columns,
                        rows = zoom.rows,
                        content = Offset(
                            (horizontal.value + focus.x) / zoom.columns,
                            (vertical.value + focus.y) / zoom.rows,
                        ),
                    ).also { pinch = it; zoom.zooming = true }

                    fun factor(now: Float, start: Float) = now.coerceAtLeast(minSpan) / start.coerceAtLeast(minSpan)
                    val start = current.span
                    zoom.zoomTo(
                        columns = if (start.x >= start.y * AXIS_SHARE) current.columns * factor(span.x, start.x) else current.columns,
                        rows = if (start.y >= start.x * AXIS_SHARE) current.rows * factor(span.y, start.y) else current.rows,
                    )
                    zoom.scrollTo(
                        Offset(current.content.x * zoom.columns - focus.x, current.content.y * zoom.rows - focus.y)
                    )
                }
                // The finger left at the end of a pinch neither scrolls nor taps.
                if (pinch != null) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        } finally {
            if (pinch != null) zoom.zooming = false
        }
    }
}

/** A pinch as it began: the two [fingers], their [span], the zooms, and the unzoomed point between them. */
private class Pinch(
    val fingers: Any,
    val span: Offset,
    val columns: Float,
    val rows: Float,
    val content: Offset,
)

/**
 * Before a scrolling modifier for [state]: scrolls it to where the pinch asked, once the zoomed
 * content is measured and so in the frame that draws it.
 */
@Composable
internal fun Modifier.followZoom(zoom: ScheduleZoom, state: ScrollState, axis: (Offset) -> Float): Modifier {
    val applied = remember(zoom, state) { Applied(zoom.scroll) }
    return layout { measurable, constraints ->
        val target = zoom.scroll
        val placeable = measurable.measure(constraints)
        if (target != applied.scroll) {
            applied.scroll = target
            if (target != null) state.dispatchRawDelta(axis(target) - state.value)
        }
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

private class Applied(var scroll: Offset?)
