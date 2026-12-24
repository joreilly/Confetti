package dev.johnoreilly.confetti.wear.sessiondetails

import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.johnoreilly.confetti.presentation.SessionDetailsComponent

context(components: WearComponents)
@Composable
fun SessionDetailsRoute(
    component: SessionDetailsComponent,
) {
    val uiState by component.uiState.collectAsStateWithLifecycle()
    SessionDetailView(
        uiState = uiState,
        navigateToSpeaker = { component.onSpeakerClicked(it) }
    )
}
