package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.johnoreilly.confetti.decompose.ConferencePage

/**
 * What is open beside the list being drawn, for it to mark and to start at; null when the list has
 * the window to itself.
 */
val LocalOpenDetail = compositionLocalOf<ConferencePage?> { null }

/** Marks the item of a list that is open beside it, behind its card and [outset] around it. */
@Composable
internal fun Modifier.markOpenDetail(page: ConferencePage, outset: Dp = 0.dp): Modifier {
    if (LocalOpenDetail.current != page) return this
    val color = MaterialTheme.colorScheme.secondaryContainer
    return drawBehind {
        val around = outset.toPx()
        drawRect(color, Offset(-around, -around), Size(size.width + 2 * around, size.height + 2 * around))
    }
}

/** The size class of a list's pane, in a window of this one: as narrow as a phone. */
internal fun WindowSizeClass.listPane() = WindowSizeClass(minWidthDp = 0, minHeightDp = minHeightDp)

/** A [list], with what was opened from it beside it in a pane of its own; without a [detail] the list has all the room. */
@Composable
internal fun ListDetailLayout(list: @Composable () -> Unit, detail: (@Composable () -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Box(if (detail != null) Modifier.width(ListPaneWidth).clipToBounds() else Modifier.weight(1f)) { list() }
        if (detail != null) {
            Box(Modifier.weight(1f).clipToBounds()) { detail() }
        }
    }
}

/** Room for the home page's navigation rail too. */
private val ListPaneWidth = 440.dp
