package dev.johnoreilly.confetti.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.scene.SceneStrategy
import androidx.window.core.layout.WindowSizeClass
import dev.johnoreilly.confetti.presentation.ConferencePage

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

/** Whether the page is opened from a list, and so is shown beside it where there is room. */
internal val ConferencePage.isDetail: Boolean
    get() = when (this) {
        is ConferencePage.Session, is ConferencePage.Speaker, ConferencePage.Venue, ConferencePage.Settings -> true
        is ConferencePage.Home, ConferencePage.Search, ConferencePage.Assistant -> false
    }

/** Where Material's list-detail scaffold puts the page. The home page's pane has its navigation rail too. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun ConferencePage.paneMetadata(): Map<String, Any> = when {
    isDetail -> ListDetailSceneStrategy.detailPane()
    this is ConferencePage.Home -> ListDetailSceneStrategy.listPane() + ListDetailSceneStrategy.preferredPaneSize(width = 440.dp)
    else -> ListDetailSceneStrategy.listPane()
}

/** Whether the window has room for a list and what was opened from it, side by side. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun hasRoomForTwoPanes(): Boolean =
    calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2()).maxHorizontalPartitions > 1

/**
 * Shows a list and what was opened from it side by side, where the window has room for both. Until
 * something is open ([hasDetail]) the list has the window to itself.
 *
 * Null in a window that never had the room, as on a phone, for the app's own transitions. One that
 * had it stays in the list-detail scene when it narrows, or shows a list alone: Compose fails to
 * measure a list that moves out of that scene (a NullPointerException in LookaheadDelegate).
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun rememberListDetailStrategy(hasDetail: Boolean): SceneStrategy<ConferencePage>? {
    val directive = calculatePaneScaffoldDirective(currentWindowAdaptiveInfoV2())
    var hadRoom by remember { mutableStateOf(false) }
    if (directive.maxHorizontalPartitions > 1) hadRoom = true
    if (!hadRoom) return null
    return rememberListDetailSceneStrategy(
        shouldHandleSinglePaneLayout = true,
        backNavigationBehavior = BackNavigationBehavior.PopLatest,
        directive = if (hasDetail) directive else directive.copy(maxHorizontalPartitions = 1),
    )
}

/** The size class of a list's pane, in a window of this one: as narrow as a phone. */
internal fun WindowSizeClass.listPane() = WindowSizeClass(minWidthDp = 0, minHeightDp = minHeightDp)
