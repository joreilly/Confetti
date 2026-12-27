package dev.johnoreilly.confetti.ui.livery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.decompose.HomeComponent
import dev.johnoreilly.confetti.decompose.SpeakersComponent
import dev.johnoreilly.confetti.decompose.SpeakersUiState
import dev.johnoreilly.confetti.preview.sampleSpeakers
import dev.johnoreilly.confetti.ui.HomeView
import kotlinx.coroutines.flow.Flow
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
        with(components) { HomeView(remember(conference) { PreviewHome(conference) }) }
    }
}

/** The home screen on its Speakers tab, with one upcoming bookmark. */
private class PreviewHome(override val conference: String) : HomeComponent {
    override val user: User? = null
    override val upcomingBookmarksCount: Flow<Int> = flowOf(1)
    override val stack: Value<ChildStack<*, HomeComponent.Child>> =
        MutableValue(ChildStack("speakers", HomeComponent.Child.Speakers(PreviewSpeakers(conference))))

    override suspend fun isAgentEnabled() = false
    override fun onSessionsTabClicked() = Unit
    override fun onSpeakersTabClicked() = Unit
    override fun onBookmarksTabClicked() = Unit
    override fun onAccountTabClicked() = Unit
    override fun onSearchClicked() = Unit
    override fun onSwitchConferenceClicked() = Unit
    override fun onAgentClicked() = Unit
    override fun onSignInClicked() = Unit
    override fun onSignOutClicked() = Unit
    override fun onShowSettingsClicked() = Unit
    override fun onBackClicked() = Unit
}

/** Without photos: a photo in a Livery card may or may not be in a render, so its picture would change by itself. */
private class PreviewSpeakers(conference: String) : SpeakersComponent {
    override val uiState: Value<SpeakersUiState> =
        MutableValue(SpeakersUiState.Success(conference, sampleSpeakers.map { it.copy(photoUrl = null) }))

    override fun onSpeakerClicked(id: String) = Unit
}
