package dev.johnoreilly.confetti.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Keeps a page's content clear of what covers the sides of the window: in landscape, the camera
 * cutout and the navigation buttons. It goes on the content rather than the page, whose background
 * still reaches the edges, and adds nothing on a side something around it already keeps clear.
 */
@Composable
fun Modifier.sideInsetsPadding(): Modifier =
    windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
