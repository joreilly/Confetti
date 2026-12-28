package dev.johnoreilly.confetti.ui.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.ConferenceNavigation
import dev.johnoreilly.confetti.decompose.ConferencePage
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.HomeTab
import dev.johnoreilly.confetti.decompose.SpeakersComponent
import dev.johnoreilly.confetti.decompose.SpeakersUiState
import dev.johnoreilly.confetti.preview.sampleSpeakers
import dev.johnoreilly.confetti.ui.HomeFrame
import dev.johnoreilly.confetti.ui.speakers.SpeakersUI
import dev.johnoreilly.confetti.utils.currentWindowSizeClass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/*
 * The app's own home screen in a conference's look: the navigation (a rail in a wide window, a
 * bottom bar in a narrow one) beside the speakers' cards, which are Livery's.
 */

@Preview(name = "Rail, Confetti", widthDp = 914, heightDp = 411, showBackground = true)
@Composable
internal fun LiveryHomeRailConfettiPreview() = LiveryHomePreview("fosdem2026")

@Preview(name = "Rail, droidcon", widthDp = 914, heightDp = 411, showBackground = true)
@Composable
internal fun LiveryHomeRailDroidconPreview() = LiveryHomePreview("droidconlondon2026")

@Preview(name = "Rail, KotlinConf", widthDp = 914, heightDp = 411, showBackground = true)
@Composable
internal fun LiveryHomeRailKotlinConfPreview() = LiveryHomePreview("kotlinconf2026")

@Preview(name = "Bottom bar, droidcon", widthDp = 411, heightDp = 640, showBackground = true)
@Composable
internal fun LiveryHomeBottomBarDroidconPreview() = LiveryHomePreview("droidconlondon2026")

@Preview(name = "Bottom bar, KotlinConf", widthDp = 411, heightDp = 640, showBackground = true)
@Composable
internal fun LiveryHomeBottomBarKotlinConfPreview() = LiveryHomePreview("kotlinconf2026")

@Composable
private fun LiveryHomePreview(conference: String) = LiveryPreviewColumn { components ->
    components.ConferenceTheme(conference, themeColor = null) {
        val home = remember(conference) { PreviewHome(conference) }
        val speakers = remember(conference) { PreviewSpeakers(conference) }
        val navigation = remember(conference) { ConferenceNavigation(ConferencePage.Home(HomeTab.Speakers)) }
        HomeFrame(home, navigation) { topBarNavigationIcon, topBarActions, _ ->
            with(components) {
                SpeakersUI(
                    component = speakers,
                    windowSizeClass = currentWindowSizeClass(),
                    topBarNavigationIcon = topBarNavigationIcon,
                    topBarActions = topBarActions,
                )
            }
        }
    }
}

/** The home screen, with one upcoming bookmark. */
private class PreviewHome(override val conference: String) : HomeComponent {
    override val user: User? = null
    override val upcomingBookmarksCount: Flow<Int> = flowOf(1)

    override suspend fun isAgentEnabled() = false
    override fun onSearchClicked() = Unit
    override fun onAgentClicked() = Unit
}

/** Without photos: a photo in a Livery card may or may not be in a render, so its picture would change by itself. */
private class PreviewSpeakers(conference: String) : SpeakersComponent {
    override val uiState: StateFlow<SpeakersUiState> =
        MutableStateFlow(SpeakersUiState.Success(conference, sampleSpeakers.map { it.copy(photoUrl = null) }))

    override fun onSpeakerClicked(id: String) = Unit
}
