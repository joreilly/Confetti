package dev.johnoreilly.confetti.livery

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent.Message
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.martinBonninSpeaker
import dev.johnoreilly.confetti.preview.lightningSession
import dev.johnoreilly.confetti.ui.ConferenceAgentView
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The assistant's answers show what they are about in the conference's own Livery designs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AssistantCardsTest {
    @get:Rule val compose = createComposeRule()

    private val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) = Unit
    }
    private val liverySlot = SemanticsMatcher("is a Livery slot") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true
    }

    @Test fun anAnswersRowsAreTheConferencesDesignsExpandAndOpenTheirPages() {
        val styling = confettiLiveryStyling(
            ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false,
        )
        val components = LiveryComponents(
            styling,
            TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY),
        )
        val assistant = FakeAssistant(
            listOf(
                Message.User("Any short Compose talks? And is Martin speaking?"),
                Message.ToolCall("searchSessions(query=Compose)"),
                Message.Agent("**${lightningSession.title}**, at 14:50 in Veilingzaal. ${martinBonninSpeaker.name} is speaking too."),
                Message.Cards(listOf(lightningSession), listOf(martinBonninSpeaker)),
            )
        )
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                // As the app's ConferenceTheme does, which needs the app's settings.
                LaunchedEffect(Unit) { styling.catalog(assistant.conference)?.watchDesigns(assistant.conference) }
                ComponentsPreview(components) { ConferenceAgentView(assistant, onCloseClick = {}) }
            }
        }
        val title = hasText(lightningSession.title) and hasAnyAncestor(liverySlot)
        val speaker = hasText(martinBonninSpeaker.name) and hasAnyAncestor(liverySlot)
        val summary = hasText(lightningSession.sessionDescription!!) and hasAnyAncestor(liverySlot)
        compose.waitUntil(20_000) {
            compose.onAllNodes(title).fetchSemanticsNodes().size == 1 && compose.onAllNodes(speaker).fetchSemanticsNodes().size == 1
        }
        fun heights() = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { with(compose.density) { it.size.height.toDp().value } }
        // Quiet rows, not cards: two lines each.
        val collapsed = heights()
        assertTrue("$collapsed", collapsed.size == 2 && collapsed.all { it in 40f..64f })

        // The arrow shows the first paragraph in place, and the row grows for it.
        compose.onNode(hasContentDescription("Show more about ${lightningSession.title}")).performClick()
        compose.waitUntil(5_000) { heights().first() > collapsed.first() + 10 }
        compose.onNode(summary).assertIsDisplayed()
        assertEquals(emptyList<String>(), assistant.opened)
        compose.onNode(hasContentDescription("Show less about ${lightningSession.title}")).performClick()
        compose.waitUntil(5_000) { heights().first() == collapsed.first() }

        compose.onNode(title).performClick()
        compose.onNode(speaker).performClick()
        compose.waitUntil(5_000) { assistant.opened.size == 2 }
        assertEquals(listOf("session ${lightningSession.id}", "speaker ${martinBonninSpeaker.id}"), assistant.opened)
    }

    private class FakeAssistant(messages: List<Message>) : ConferenceAgentComponent {
        val opened = mutableListOf<String>()
        override val conference = "kotlinconf2026"
        override val uiState: Value<ConferenceAgentComponent.UiState> =
            MutableValue(ConferenceAgentComponent.UiState(messages))

        override fun onSessionClicked(id: String) { opened += "session $id" }
        override fun onSpeakerClicked(id: String) { opened += "speaker $id" }
        override fun updateInputText(text: String) = Unit
        override fun sendMessage() = Unit
        override fun restartChat() = Unit
    }
}
