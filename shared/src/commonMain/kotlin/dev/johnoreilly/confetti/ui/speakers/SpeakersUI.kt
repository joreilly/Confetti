package dev.johnoreilly.confetti.ui.speakers

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.window.core.layout.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.johnoreilly.confetti.ui.HomeScaffold
import confetti.shared.generated.resources.Res
import confetti.shared.generated.resources.speakers
import dev.johnoreilly.confetti.presentation.SpeakerDetailsComponent
import dev.johnoreilly.confetti.presentation.SpeakerDetailsUiState
import dev.johnoreilly.confetti.presentation.SpeakersComponent
import dev.johnoreilly.confetti.presentation.SpeakersUiState
import dev.johnoreilly.confetti.ui.component.ErrorView
import dev.johnoreilly.confetti.ui.component.LoadingView
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SpeakersUI(
    component: SpeakersComponent,
    windowSizeClass: WindowSizeClass,
    topBarNavigationIcon: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
) {
    val uiState by component.uiState.collectAsStateWithLifecycle()

    val title = stringResource(Res.string.speakers)
    val conference = (uiState as? SpeakersUiState.Success)?.conference
    HomeScaffold(
        title = title,
        titleContent = conference?.let { { components.TopBarTitle(it, title) } },
        windowSizeClass = windowSizeClass,
        topBarNavigationIcon = topBarNavigationIcon,
        topBarActions = topBarActions,
    ) {
        when (val state = uiState) {
            is SpeakersUiState.Success -> {
                SpeakerGridView(state.conference, state.speakers, component::onSpeakerClicked)
            }
            is SpeakersUiState.Loading -> LoadingView()
            is SpeakersUiState.Error -> ErrorView {}
        }
    }
}

@Composable
context(components: ConferenceComponents)
fun SpeakerDetailsUI(component: SpeakerDetailsComponent, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val uiState by component.uiState.collectAsStateWithLifecycle()

    Box(modifier.background(MaterialTheme.colorScheme.background)) {
        when (val state = uiState) {
            is SpeakerDetailsUiState.Loading -> LoadingView()
            is SpeakerDetailsUiState.Error -> ErrorView()
            is SpeakerDetailsUiState.Success -> SpeakerDetailsView(
                conference = state.conference,
                speaker = state.details,
                isBookmarked = { state.bookmarks.contains(it) },
                addBookmark = component::addBookmark,
                removeBookmark = component::removeBookmark,
                onNavigateToSignIn = component::onSignInClicked,
                isLoggedIn = component.isLoggedIn,
                navigateToSession = component::onSessionClicked,
                popBack = component::onCloseClicked,
                onSocialLinkClicked = uriHandler::openUri
            )
        }
    }
}
