package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.experimental.panels.ChildPanelsLayout
import com.arkivanov.decompose.router.panels.ChildPanelsMode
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

/**
 * A list, and what was opened from it: beside it in two panes, or over it in one. Until something is
 * open ([hasDetails]) the list has the window to itself, where Decompose's own layout would keep the
 * other pane empty.
 */
@OptIn(ExperimentalDecomposeApi::class)
internal class ListDetailLayout(private val hasDetails: Boolean) : ChildPanelsLayout {

    @Composable
    override fun Layout(
        mode: ChildPanelsMode,
        main: @Composable () -> Unit,
        details: @Composable () -> Unit,
        extra: @Composable () -> Unit,
    ) {
        val sideBySide = hasDetails && mode != ChildPanelsMode.SINGLE
        Layout(
            content = {
                main()
                details()
            },
            modifier = Modifier.fillMaxSize().clipToBounds(),
        ) { (list, detail), constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val listWidth = if (sideBySide) ListPaneWidth.roundToPx().coerceAtMost(width / 2) else width
            val detailX = if (sideBySide) listWidth + PaneSpacing.roundToPx() else 0
            val listPane = list.measure(Constraints.fixed(listWidth, height))
            val detailPane = detail.measure(Constraints.fixed(width - detailX, height))
            layout(width, height) {
                listPane.placeRelative(0, 0)
                // Closed beside the list, they are gone at once: the list has their room already.
                if (hasDetails || mode == ChildPanelsMode.SINGLE) detailPane.placeRelative(detailX, 0)
            }
        }
    }
}

/** Room for the home page's navigation rail too. */
private val ListPaneWidth = 440.dp
private val PaneSpacing = 24.dp
