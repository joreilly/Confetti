package dev.johnoreilly.confetti.utils

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.window.core.layout.WindowSizeClass

/** Width of at least 840dp: the expanded width class and above (large, extra-large). */
val WindowSizeClass.isExpanded: Boolean
    get() = isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)

/** Width under 600dp: the compact width class. */
val WindowSizeClass.isCompact: Boolean
    get() = !isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)

/**
 * The current window's size class, from the official Compose Multiplatform adaptive library
 * (`org.jetbrains.compose.material3.adaptive`). This replaces the deprecated
 * material3-window-size-class-multiplatform library (#1690), whose desktop implementation used
 * Compose internals that 1.12 removed.
 */
@Composable
fun currentWindowSizeClass(): WindowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass

/** Too short to spend its height on headers: a phone on its side. */
val WindowSizeClass.isShort: Boolean
    get() = !isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
