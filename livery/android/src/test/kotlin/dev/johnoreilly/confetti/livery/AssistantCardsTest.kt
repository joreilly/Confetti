package dev.johnoreilly.confetti.livery

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.testing.ComposeFixture
import dev.johnoreilly.confetti.testing.composeTest
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent.Message
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.lightningSession
import dev.johnoreilly.confetti.preview.martinBonninSpeaker
import dev.johnoreilly.confetti.ui.ConferenceAgentView
import dev.johnoreilly.confetti.ui.components.ChatItemModel
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The assistant's answers show what they are about in the conference's own Livery designs. */
val AssistantCardsTest by testSuite {
    robolectricTestSuite<AssistantCardsTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            qualifiers = "w411dp-h914dp-xhdpi"
        },
    )
}

internal class AssistantCardsTestContent : RobolectricTestSuiteContent({
    testFixture { AssistantCardsTestFixture() } asContextForEach {
        composeTest("anAnswersCardsAreTheConferencesDesignsExpandAndOpenTheirPages") {
            val assistant = FakeAssistant("kotlinconf2026")
            chat(assistant)
            val summary = hasText(lightningSession.sessionDescription!!) and hasAnyAncestor(liverySlot)
            fun heights() = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { with(compose.density) { it.size.height.toDp().value } }
            // Small beside the answer: two lines each.
            val collapsed = heights()
            assertTrue(collapsed.size == 2 && collapsed.all { it in 40f..64f }, "$collapsed")

            nativeDraws = 0
            // The arrow shows the first paragraph in place, and the card grows for it.
            compose.onNode(hasContentDescription("Show more about ${lightningSession.title}")).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { heights().first() > collapsed.first() + 10 }
            compose.onNode(summary).assertIsDisplayed()
            assertEquals(emptyList<String>(), assistant.opened)
            compose.onNode(hasContentDescription("Show less about ${lightningSession.title}")).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { heights().first() == collapsed.first() }
            assertEquals(0, nativeDraws, "the design stays on screen while its data changes")

            compose.onNode(title).performClick()
            compose.onNode(speaker).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { assistant.opened.size == 2 }
            assertEquals(listOf("session ${lightningSession.id}", "speaker ${martinBonninSpeaker.id}"), assistant.opened)
        }

        composeTest("aSpeakersPhotoLoads") {
            chat(FakeAssistant("kotlinconf2026"))
            compose.waitUntil(timeoutMillis = 10_000) {
                val card = compose.onNode(liverySlot and hasAnyDescendant(hasText(martinBonninSpeaker.name))).captureToImage()
                // The middle of the photo: 12dp in, 38dp across.
                card.toPixelMap()[with(compose.density) { 31.dp.roundToPx() }, card.height / 2] == Color.Red
            }
        }

        /** The chat around the cards wears the conference's theme pack too, not only the cards. */
        composeTest("theBubblesTakeTheConferencesThemePack") {
            chat(FakeAssistant("kotlinconf2026"), themeColor = "0xFF008000")
            fun bubble(text: String) = compose.onNode(hasText(text, substring = true) and !hasAnyAncestor(liverySlot))
            fun draws(text: String, color: Color) = bubble(text).captureToImage().toPixelMap().let { it[0, 0] == color }
            // kotlinconf-light.json: theme.primary behind a question, theme.surface behind an answer.
            compose.waitUntil(timeoutMillis = 10_000) { draws("Any short Compose talks?", Color(0xFF6B3CF0)) }
            assertTrue(draws("is speaking too", Color.White))
        }
    }
})

private class AssistantCardsTestFixture : ComposeFixture() {
    val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) = Unit
    }
    val liverySlot = SemanticsMatcher("is a Livery slot") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true
    }

    /** Every speaker photo is this: solid red, so a test can see it was drawn. */
    val photo = Buffer().also { out ->
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
            .compress(Bitmap.CompressFormat.PNG, 100, out.outputStream())
    }.readByteString()
    val photoServer = OkHttpClient.Builder().addInterceptor { chain ->
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(photo.toResponseBody("image/png".toMediaType())).build()
    }.build()

    /** Confetti's own card composed: only while a design loads. */
    var nativeDraws = 0

    fun chat(assistant: FakeAssistant, themeColor: String? = null) {
        val styling = confettiLiveryStyling(
            ApplicationProvider.getApplicationContext(), liveryHttpClient(photoServer), analytics, refresh = false,
        )
        val components = LiveryComponents(
            styling,
            object : TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY) {
                @Composable override fun ChatItem(item: ChatItemModel) {
                    nativeDraws++
                    super.ChatItem(item)
                }
            },
        )
        compose.setContent {
            // Inspection mode around the theme alone: its defaults, without the Koin settings.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                components.ConferenceTheme(assistant.conference, themeColor) {
                    CompositionLocalProvider(LocalInspectionMode provides false) {
                        ComponentsPreview(components) { ConferenceAgentView(assistant, onCloseClick = {}) }
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 20_000) {
            compose.onAllNodes(title).fetchSemanticsNodes().size == 1 && compose.onAllNodes(speaker).fetchSemanticsNodes().size == 1
        }
    }

    val title = hasText(lightningSession.title) and hasAnyAncestor(liverySlot)
    val speaker = hasText(martinBonninSpeaker.name) and hasAnyAncestor(liverySlot)
}

private class FakeAssistant(override val conference: String) : ConferenceAgentComponent {
    val opened = mutableListOf<String>()
    override val uiState: StateFlow<ConferenceAgentComponent.UiState> =
        MutableStateFlow(ConferenceAgentComponent.UiState(listOf(
            Message.User("Any short Compose talks? And is Martin speaking?"),
            Message.ToolCall("searchSessions(query=Compose)"),
            Message.Agent("**${lightningSession.title}**, at 14:50 in Veilingzaal. ${martinBonninSpeaker.name} is speaking too."),
            Message.Cards(listOf(lightningSession), listOf(martinBonninSpeaker)),
        )))

    override fun onSessionClicked(id: String) { opened += "session $id" }
    override fun onSpeakerClicked(id: String) { opened += "speaker $id" }
    override fun updateInputText(text: String) = Unit
    override fun sendMessage() = Unit
    override fun restartChat() = Unit
    override fun downloadModel() = Unit
}
