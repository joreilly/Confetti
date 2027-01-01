package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Where the camera cutouts are in the window, in pixels; empty where the platform doesn't say. */
@Composable
internal expect fun cameraCutouts(): List<Rect>

/** What the navigation rail leaves room for at the sides of the window, and how it places its [arrangement] of tabs. */
internal class RailInsets(val windowInsets: WindowInsets, val arrangement: Arrangement.Vertical)

/**
 * Keeps the rail at the edge of the window, with any tab the camera would cover moved below it. Only
 * where the tabs don't fit around the camera, or its place isn't known, does the whole rail move in.
 */
@Composable
internal fun railInsets(tabs: Int): RailInsets {
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val movedIn = RailInsets(
        safe.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical),
        WideNavigationRailDefaults.arrangement,
    )
    val cutouts = cameraCutouts()
    if (cutouts.isEmpty()) return movedIn

    val window = LocalWindowInfo.current.containerSize
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    return with(density) {
        val padding = WideNavigationRailDefaults.ContentPadding
        val top = safe.getTop(this) + padding.calculateTopPadding().roundToPx()
        val bottom = safe.getBottom(this) + padding.calculateBottomPadding().roundToPx()
        val width = RailWidth.toPx()
        val covered = cutouts
            .filter { if (leftToRight) it.left < width else it.right > window.width - width }
            .map { (it.top.toInt() - top)..(it.bottom.toInt() - top) }
            .sortedBy { it.first }

        // Material's height for a tab with its name under its icon, and the space between two.
        val tab = maxOf(64.dp, 48.dp + 16.sp.toDp()).roundToPx()
        val space = 4.dp.roundToPx()
        val sizes = IntArray(tabs) { if (it < tabs - 1) tab + space else tab }
        val last = placeAround(covered, sizes).last() + tab
        if (last > window.height - top - bottom) {
            movedIn
        } else {
            RailInsets(
                safe.only(WindowInsetsSides.Vertical).union(WindowInsets.systemBars.only(WindowInsetsSides.Start)),
                AroundCutouts(covered),
            )
        }
    }
}

private val RailWidth = 96.dp

/** From the top down, as the rail places its tabs, but past [covered]. */
private data class AroundCutouts(val covered: List<IntRange>) : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        placeAround(covered, sizes).copyInto(outPositions)
    }
}

/** The top of each of [sizes] stacked from 0, any that would overlap one of [covered] (in order) moved below it. */
internal fun placeAround(covered: List<IntRange>, sizes: IntArray): IntArray {
    var y = 0
    return IntArray(sizes.size) { index ->
        for (range in covered) {
            if (y < range.last && y + sizes[index] > range.first) y = range.last
        }
        y.also { y += sizes[index] }
    }
}
