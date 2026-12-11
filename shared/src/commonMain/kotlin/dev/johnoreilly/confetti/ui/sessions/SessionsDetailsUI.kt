package dev.johnoreilly.confetti.ui.sessions

import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import dev.johnoreilly.confetti.decompose.SessionDetailsComponent
import dev.johnoreilly.confetti.decompose.SessionDetailsUiState
import dev.johnoreilly.confetti.share.rememberShareAction
import dev.johnoreilly.confetti.share.shareContent
import dev.johnoreilly.confetti.ui.SignInDialog
import dev.johnoreilly.confetti.ui.bookmarks.Bookmark
import dev.johnoreilly.confetti.ui.component.ErrorView
import dev.johnoreilly.confetti.ui.component.LoadingView


import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.MaterialTheme
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.MobilePreviews
import dev.johnoreilly.confetti.preview.sessionDetails
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.input.nestedscroll.nestedScroll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SessionDetailsUI(component: SessionDetailsComponent) {
    val uriHandler = LocalUriHandler.current
    var showDialog by remember { mutableStateOf(false) }

    val uiState by component.uiState.subscribeAsState()
    val isBookmarked by component.isBookmarked.collectAsState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val share = rememberShareAction()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            CenterAlignedTopAppBar(
                title = { },
                navigationIcon = {
                    IconButton(onClick = component::onCloseClicked ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    (uiState as? SessionDetailsUiState.Success)?.let { state ->
                        IconButton(onClick = { share(state.sessionDetails.shareContent(state.conference)) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share session")
                        }
                    }
                    Bookmark(
                        isBookmarked = isBookmarked,
                        onBookmarkChange = { shouldAdd ->
                            if (!component.isLoggedIn) {
                                showDialog = true
                                return@Bookmark
                            }
                            if (shouldAdd) {
                                component.addBookmark()
                            } else {
                                component.removeBookmark()
                            }
                        }
                    )
                },
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets(0.dp)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(top = innerPadding.calculateTopPadding())
                .fillMaxSize()
        ) {
            when (val state = uiState) {
                is SessionDetailsUiState.Loading -> LoadingView()
                is SessionDetailsUiState.Error -> ErrorView(onRefresh = component::refresh)

                is SessionDetailsUiState.Success ->
                    SessionDetailViewShared(
                        state.conference, state.sessionDetails,
                        component::onSpeakerClicked,
                        onRoomClick = component::onVenueClicked,
                    )
            }
        }
    }

    if (showDialog) {
        SignInDialog(
            onDismissRequest = { showDialog = false },
            onSignInClicked = component::onSignInClicked
        )
    }
}

private class PreviewSessionDetailsComponent(
    state: SessionDetailsUiState,
    bookmarked: Boolean = false,
) : SessionDetailsComponent {
    override val addErrorChannel = Channel<Int>()
    override val removeErrorChannel = Channel<Int>()
    override val uiState: Value<SessionDetailsUiState> = MutableValue(state)
    override val isBookmarked: StateFlow<Boolean> = MutableStateFlow(bookmarked)
    override val isLoggedIn: Boolean = true
    override fun refresh() {}
    override fun addBookmark() {}
    override fun removeBookmark() {}
    override fun onCloseClicked() {}
    override fun onSignInClicked() {}
    override fun onSpeakerClicked(id: String) {}
    override fun onVenueClicked() {}
}

/** The whole session screen, top bar included: back, share and bookmark. */
@MobilePreviews
@Composable
internal fun SessionDetailsUIPreview() {
    MaterialTheme {
        ComponentsPreview {
            SessionDetailsUI(
                PreviewSessionDetailsComponent(
                    SessionDetailsUiState.Success("kotlinconf2023", sessionDetails),
                    bookmarked = true,
                )
            )
        }
    }
}

/** While loading there is nothing to share yet, so only back and bookmark show. */
@Preview(name = "Loading", widthDp = 411, heightDp = 300, showBackground = true)
@Composable
internal fun SessionDetailsUILoadingPreview() {
    MaterialTheme {
        ComponentsPreview {
            SessionDetailsUI(PreviewSessionDetailsComponent(SessionDetailsUiState.Loading))
        }
    }
}
