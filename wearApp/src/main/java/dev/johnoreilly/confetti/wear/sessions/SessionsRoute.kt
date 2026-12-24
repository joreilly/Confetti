package dev.johnoreilly.confetti.wear.sessions

import dev.johnoreilly.confetti.wear.components.WearComponents
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.johnoreilly.confetti.BuildConfig
import dev.johnoreilly.confetti.presentation.SessionsUiState

context(components: WearComponents)
@Composable
fun SessionsRoute(
    component: ConferenceSessionsComponent,
) {
    val uiState by component.uiState.collectAsStateWithLifecycle()

    if (!BuildConfig.DEBUG) {
        ReportDrawnWhen {
            uiState is SessionsUiState.Success
        }
    }

    SessionsScreen(
        uiState = uiState,
        sessionSelected = component::onSessionClicked,
        addBookmark = if (component.canBookmark) { { component.addBookmark(it) } } else null,
        removeBookmark = if (component.canBookmark) { { component.removeBookmark(it) } } else null,
        onRetry = component::refresh,
    )
}

