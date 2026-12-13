package dev.johnoreilly.confetti.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

private val ConfettiGreen = Color(0xFF7ED9A0)

private val TvColors = darkColorScheme(
    primary = ConfettiGreen,
    onPrimary = Color(0xFF00391C),
    primaryContainer = Color(0xFF1B5E20),
    onPrimaryContainer = Color(0xFFB7F2C8),
    secondary = Color(0xFFB5CCB9),
    background = Color(0xFF101411),
    onBackground = Color(0xFFE0E4DD),
    surface = Color(0xFF181D19),
    onSurface = Color(0xFFE0E4DD),
    surfaceVariant = Color(0xFF26302A),
    onSurfaceVariant = Color(0xFFC0C9C0),
)

/** Dark, high-contrast theme: displays are read from across a room or hallway. */
@Composable
fun ConfettiTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = TvColors) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            content()
        }
    }
}
