package dev.johnoreilly.confetti.ui.sessions

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import dev.johnoreilly.confetti.decompose.SessionsComponent
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.permissions.rememberNotificationPermissionState
import dev.johnoreilly.confetti.ui.HomeScaffold
import dev.johnoreilly.confetti.utils.isExpanded
import dev.johnoreilly.confetti.utils.isShort
import kotlinx.coroutines.flow.receiveAsFlow

@Composable
context(components: ConferenceComponents)
fun SessionsUI(
    component: SessionsComponent,
    windowSizeClass: WindowSizeClass,
    topBarNavigationIcon: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
    snackbarHostState: SnackbarHostState
) {
    val uiState by component.uiState.subscribeAsState()

    val notificationPermissionState =
        rememberNotificationPermissionState((uiState as? SessionsUiState.Success)?.notificationsActive)

    val title = (uiState as? SessionsUiState.Success)?.conferenceName ?: ""
    val conference = (uiState as? SessionsUiState.Success)?.conference
    HomeScaffold(
        title = title,
        titleContent = conference?.let { { components.TopBarTitle(it, title) } },
        windowSizeClass = windowSizeClass,
        topBarNavigationIcon = topBarNavigationIcon,
        topBarActions = topBarActions,
    ) {
        val pagerState = rememberSchedulePagerState(uiState)
        Column(modifier = Modifier.fillMaxSize()) {
            if (windowSizeClass.isExpanded) {
                SessionListGridView(
                    uiState = uiState,
                    sessionSelected = component::onSessionClicked,
                    onRefresh = {},
                    addBookmark = {},
                    removeBookmark = {},
                    onNavigateToSignIn = {},
                    onTrackSelectionChanged = component::onTrackSelectionChanged,
                    isLoggedIn = component.isLoggedIn,
                    speakerSelected = component::onSpeakerClicked,
                    pagerState = pagerState,
                    daysScrollAway = windowSizeClass.isShort,
                )
            } else {
                SessionListView(
                    uiState = uiState,
                    sessionSelected = component::onSessionClicked,
                    addBookmark = {
                        // Bookmarks might be sent as notifications
                        notificationPermissionState.maybeRequest()
                        component.addBookmark(it)
                    },
                    removeBookmark = component::removeBookmark,
                    onRefresh = component::refresh,
                    onNavigateToSignIn = component::onSignInClicked,
                    onTrackSelectionChanged = component::onTrackSelectionChanged,
                    isLoggedIn = component.isLoggedIn,
                    speakerSelected = component::onSpeakerClicked,
                    pagerState = pagerState,
                    daysScrollAway = windowSizeClass.isShort,
                )
            }
        }
    }


    val addErrorCount by component.addErrorChannel.receiveAsFlow()
        .collectAsStateWithLifecycle(initialValue = 0)
    LaunchedEffect(addErrorCount) {
        if (addErrorCount > 0) {
            snackbarHostState.showSnackbar(
                message = "Error while adding bookmark",
                duration = SnackbarDuration.Short,
            )
        }
    }

    val removeErrorCount by component.removeErrorChannel.receiveAsFlow()
        .collectAsStateWithLifecycle(initialValue = 0)
    LaunchedEffect(removeErrorCount) {
        if (removeErrorCount > 0) {
            snackbarHostState.showSnackbar(
                message = "Error while removing bookmark",
                duration = SnackbarDuration.Short,
            )
        }
    }

}
