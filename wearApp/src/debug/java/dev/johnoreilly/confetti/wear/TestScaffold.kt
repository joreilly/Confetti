package dev.johnoreilly.confetti.wear

import dev.johnoreilly.confetti.preview.PreviewImages
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.TimeText
import dev.johnoreilly.confetti.wear.preview.FixedTimeSource
import dev.johnoreilly.confetti.wear.ui.ConfettiTheme
import dev.johnoreilly.confetti.wear.ui.toColor

@Composable
fun TestScaffold(
    components: WearComponents = NativeWearComponents,
    content: @Composable context(WearComponents) () -> Unit,
) {
    AppScaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        timeText = { TimeText(timeSource = FixedTimeSource) }
    ) {
        ConfettiTheme(seedColor = null.toColor()) {
            PreviewImages { content(components) }
        }
    }
}
