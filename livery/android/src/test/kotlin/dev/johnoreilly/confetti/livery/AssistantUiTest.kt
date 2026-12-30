package dev.johnoreilly.confetti.livery

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.testing.ComposeFixture
import dev.johnoreilly.confetti.testing.composeTest
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AssistantUi
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent
import dev.johnoreilly.confetti.decompose.ConferenceAgentComponent.Message
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.lightningSession
import dev.johnoreilly.confetti.preview.martinBonninSpeaker
import dev.johnoreilly.confetti.ui.ConferenceAgentView
import dev.johnoreilly.confetti.ui.livery.AssistantContracts
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import java.io.File
import java.util.Collections
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A UI the assistant's model writes in A2UI: what the model is told, what it is held to, and what is drawn. */
val AssistantUiTest by testSuite {
    robolectricTestSuite<AssistantUiTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            qualifiers = "w411dp-h914dp-xhdpi"
        },
    )
}

internal class AssistantUiTestContent : RobolectricTestSuiteContent({
    testFixture { AssistantUiTestFixture() } asContextForEach {
        test("theModelIsToldEveryComponentAndEveryTemplatesUrl") {
            val told = ui.instructions()
            System.getProperty("confetti.pictures")?.let { File(it, "instructions.txt").writeText(told) }
            val basic = listOf(
                "Text", "Image", "Icon", "Video", "AudioPlayer", "Row", "Column", "List", "Card", "Tabs", "Modal", "Divider",
                "Button", "TextField", "CheckBox", "ChoicePicker", "Slider", "DateTimeInput",
            )
            for (name in basic + "formatString" + "openUrl") assertTrue("\"$name\"" in told, name)
            val livery = listOf(
                "ConfettiChatItem", "ConfettiSession", "ConfettiSessionHeader", "ConfettiSpeaker", "ConfettiSpeakerHeader",
                "ConfettiConference", "ConfettiSection", "ConfettiTitle", "ConfettiBreak", "ConfettiPromo",
            )
            assertEquals(livery.size, AssistantContracts.size)
            for (name in livery) {
                assertTrue("\"$name\"" in told, name)
                assertTrue(Regex("""- $name, design .*"sha256": "[0-9a-f]{64}", "url": "https://\S+\.rc"""").containsMatchIn(told), "a template for $name")
            }
        }

        test("factsAreBoundNeverWritten") {
            assertRefused("title must be bound", """[${root("a")},{"id":"a","component":"ConfettiSession","title":"My own talk"}]""")
            assertRefused("there is no /sessions/nope", """[${root("a")},{"id":"a","component":"ConfettiSession","title":{"path":"/sessions/nope/title"}}]""")
            assertRefused("writes the time 14:50", """[${root("a")},{"id":"a","component":"Text","text":"At 14:50"}]""")
            assertRefused(
                "not to several",
                """[${root("a")},{"id":"a","component":"ConfettiChatItem","title":{"path":"$session/title"},"detail":{"path":"$speaker/tagline"}}]""",
            )
            // A speaker isn't a session.
            assertRefused("/sessions/<id>", """[${root("a")},{"id":"a","component":"ConfettiSession","title":{"path":"$speaker/name"}}]""")
            assertRefused("there is no $session/price", """[${root("a")},{"id":"a","component":"Text","text":{"path":"$session/price"}}]""")
        }

        test("onlyWhatTheAppHasIsShown") {
            assertRefused("isn't valid JSON", "[{")
            assertRefused("\"root\"", """[{"id":"a","component":"Text","text":"Hi"}]""")
            assertRefused("isn't a component", """[${root("a", "b")},{"id":"a","component":"Text","text":"Hi"}]""")
            assertRefused("contains itself", """[${root("a")},{"id":"a","component":"Card","child":"root"}]""")
            // The renderer's own check, against the catalog's schema.
            assertRefused("Carousel", """[${root("a")},{"id":"a","component":"Carousel"}]""")
            assertRefused("text", """[${root("a")},{"id":"a","component":"Text"}]""")
            assertRefused("there is no event buy", """[${root("a")},{"id":"t","component":"Text","text":"Buy"},{"id":"a","component":"Button","child":"t","action":{"event":{"name":"buy"}}}]""")
            val card = """"component":"ConfettiSession","title":{"path":"$session/title"}"""
            assertRefused("template must be one of", """[${root("a")},{"id":"a",$card,"template":{"sha256":"${"0".repeat(64)}","url":"https://example.com/x.rc"}}]""")
            assertRefused("no design neon", """[${root("a")},{"id":"a",$card,"design":"neon"}]""")
            assertRefused("only for", """[${root("a")},{"id":"a","component":"ConfettiSpeaker","name":{"path":"$speaker/name"},"design":"kotlinconf-speaker-creator"}]""")
            assertRefused("no input sets /form/topic", """[${root("a")},{"id":"a","component":"Text","text":{"path":"/form/topic"}}]""")
            assertRefused("full width", """[${root("a", name = "Row")},{"id":"a",$card}]""")
            assertEquals("accepted", problems("""[${root("a")},{"id":"a",$card}]"""))
        }

        test("everyTemplateItIsToldOfIsAccepted") {
            val told = runBlocking { ui.instructions() }
            val bound = mapOf("Conference" to "/conference/name", "Speaker" to "$speaker/name", "SpeakerHeader" to "$speaker/name")
            val templates = Regex("""- Confetti(\w+), design "([\w-]+)" .*(\{"sha256": .*\})""").findAll(told)
                .filter { ", only for" !in it.value }.toList()
            assertTrue(templates.size >= 10, "${templates.size}")
            for (match in templates) {
                val (name, design, template) = match.destructured
                val input = if (name in bound) "name" else if (name == "Promo") "headline" else "title"
                val value = when (name) {
                    "Section", "Title" -> "\"Yours\""
                    "Promo" -> "\"Watch it\",\"cta\":\"Watch\",\"url\":{\"path\":\"$session/recording\"}"
                    else -> """{"path":"${bound[name] ?: "$session/title"}"}"""
                }
                val component = """"component":"Confetti$name","$input":$value"""
                assertEquals("accepted", problems("""[${root("a", "b")},{"id":"a",$component,"template":$template},{"id":"b",$component,"design":"$design"}]"""), design)
            }
        }

        composeTest("aPlanDrawsTheConferencesCardsAndItsTapsReachTheApp") {
            val assistant = chat(
                """[${root("h1", "s1", "h2", "s2", "more")},
                  {"id":"h1","component":"Text","variant":"h5","text":"Start here"},
                  {"id":"s1","component":"ConfettiChatItem","title":{"path":"$session/title"}},
                  {"id":"h2","component":"Text","variant":"h5","text":"Meet the speaker"},
                  {"id":"s2","component":"ConfettiChatItem","title":{"path":"$speaker/name"}},
                  {"id":"more","component":"Button","child":"moreText","action":{"event":{"name":"ask","context":{"question":"What else is on that afternoon?"}}}},
                  {"id":"moreText","component":"Text","text":"What else is on?"}]""",
                "Here is a short plan for the afternoon.",
            )
            val title = hasText(lightningSession.title) and hasAnyAncestor(liverySlot)
            compose.waitUntil(timeoutMillis = 20_000) {
                compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 2 && compose.onAllNodes(title).fetchSemanticsNodes().size == 1
            }
            keepPicture("plan")
            // The arrow opens the summary in place: the app's own, wired without the model saying so.
            compose.onNode(hasContentDescription("Show more about ${lightningSession.title}")).performClick()
            compose.waitUntil(timeoutMillis = 5_000) {
                compose.onAllNodes(hasText(lightningSession.sessionDescription!!) and hasAnyAncestor(liverySlot)).fetchSemanticsNodes().size == 1
            }
            keepPicture("plan-open")
            compose.onNode(title).performClick()
            compose.onNode(hasText(martinBonninSpeaker.name) and hasAnyAncestor(liverySlot)).performScrollTo().performClick()
            compose.onNode(hasText("What else is on?")).performScrollTo().performClick()
            compose.waitUntil(timeoutMillis = 5_000) { assistant.did.size == 3 }
            assertEquals(
                listOf("session ${lightningSession.id}", "speaker ${martinBonninSpeaker.id}", "asks What else is on that afternoon?"),
                assistant.did,
            )
        }

        composeTest("aFormAsksWithWhatWasPicked") {
            val assistant = chat(
                """[${root("card")},
                  {"id":"card","component":"Card","child":"col"},
                  {"id":"col","component":"Column","children":["q","pick","go"]},
                  {"id":"q","component":"Text","text":"What are you here for?","variant":"h5"},
                  {"id":"pick","component":"ChoicePicker","variant":"mutuallyExclusive","displayStyle":"chips","options":[{"label":"Compose","value":"Compose"},{"label":"AI","value":"AI"}],"value":{"path":"/form/topic"}},
                  {"id":"go","component":"Button","child":"goText","variant":"primary","action":{"event":{"name":"ask","context":{"question":{"call":"formatString","args":{"value":"Plan my day around ${'$'}{/form/topic}"},"returnType":"string"}}}}},
                  {"id":"goText","component":"Text","text":"Plan my day"}]""",
                "Tell me a little about what you want.",
            )
            compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodes(hasText("Compose")).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasText("Compose")).performClick()
            compose.waitForIdle()
            keepPicture("form")
            compose.onNode(hasText("Plan my day")).performClick()
            compose.waitUntil(timeoutMillis = 5_000) { assistant.did.isNotEmpty() }
            assertTrue(assistant.did.single().let { it.startsWith("asks Plan my day around") && "Compose" in it }, "${assistant.did}")
        }

        /** State built on another thread while the screen is drawn crashes Compose, now and then. */
        composeTest("aUisStateIsOnlyTouchedOnTheUiThread") {
            val ui = (check("""[${root("s")},{"id":"s","component":"ConfettiChatItem","title":{"path":"$session/title"}}]""") as AssistantUi.Checked.Ok).ui
            val elsewhere = Collections.synchronizedSet(mutableSetOf<String>())
            val main = Looper.getMainLooper().thread
            val observer = Snapshot.registerGlobalWriteObserver { if (Thread.currentThread() != main) elsewhere += "${Thread.currentThread().name}: $it" }
            try {
                compose.setContent {
                    val scope = rememberCoroutineScope()
                    remember { this.ui.surface(ui, scope) }.Content(onAsk = {}, onOpenSession = {}, onOpenSpeaker = {}, modifier = Modifier)
                }
                val more = hasContentDescription("Show more about ${lightningSession.title}")
                compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodes(more).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(more).performClick()
                compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText(lightningSession.sessionDescription!!)).fetchSemanticsNodes().isNotEmpty() }
            } finally {
                observer.dispose()
            }
            assertEquals(emptySet<String>(), elsewhere)
        }

        composeTest("aNamedTemplateIsTheOneDrawn") {
            val told = runBlocking { ui.instructions() }
            val template = Regex("""- ConfettiSession, design "kotlinconf-session" .*(\{"sha256": .*\})""").find(told)!!.groupValues[1]
            chat(
                """[${root("head", "s", "p", "a")},
                  {"id":"head","component":"ConfettiSessionHeader","title":{"path":"$session/title"}},
                  {"id":"s","component":"ConfettiSession","title":{"path":"$session/title"},"template":$template},
                  {"id":"p","component":"ConfettiSpeaker","name":{"path":"$speaker/name"}},
                  {"id":"a","component":"Text","text":{"path":"$session/summary"}}]""",
                "The talk, and who gives it.",
            )
            compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            compose.waitForIdle()
            keepPicture("detail")
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
            assertTrue(tags.any { it.endsWith(":kotlinconf-session") }, "$tags")
        }
    }
})

private class AssistantUiTestFixture : ComposeFixture() {
    val conference = "kotlinconf2026"
    val components = LiveryComponents(
        confettiLiveryStyling(
            ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()),
            object : AnalyticsLogger { override fun logEvent(event: AnalyticsEvent) = Unit },
            // Where the app's templates are, but drawn from the bundled ones.
            templatesUrl = "https://raw.githubusercontent.com/joreilly/Confetti/livery-templates/catalogs", refresh = false,
        ),
        TrackedNativeComponents(),
    )
    val ui = checkNotNull(components.assistantUi(conference))
    val facts = AssistantUi.Facts(
        sessions = listOf(lightningSession), speakers = listOf(martinBonninSpeaker),
        conferenceName = "KotlinConf 2026", conferenceDates = "2026-05-21",
    )
    val session = "/sessions/${lightningSession.id}"
    val speaker = "/speakers/${martinBonninSpeaker.id}"

    fun check(components: String) = runBlocking { ui.check(components, facts) }
    fun problems(components: String) =
        (check(components) as? AssistantUi.Checked.Refused)?.problems?.joinToString("\n") ?: "accepted"

    fun assertRefused(why: String, components: String) =
        problems(components).let { assertTrue(why in it, it) }

    fun root(vararg children: String, name: String = "Column") =
        """{"id":"root","component":"$name","children":[${children.joinToString { "\"$it\"" }}]}"""

    val liverySlot = SemanticsMatcher("a card drawn by a Livery design") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true
    }

    fun chat(components: String, answer: String): FakePlanner {
        val checked = check(components)
        val assistant = FakePlanner((checked as? AssistantUi.Checked.Ok ?: error("$checked")).ui, answer)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                this.components.ConferenceTheme(conference, null) {
                    CompositionLocalProvider(LocalInspectionMode provides false) {
                        ComponentsPreview(this.components) { ConferenceAgentView(assistant, onCloseClick = {}) }
                    }
                }
            }
        }
        return assistant
    }

    fun keepPicture(name: String) {
        val dir = System.getProperty("confetti.pictures") ?: return
        File(dir, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

private class FakePlanner(ui: AgentUi, answer: String) : ConferenceAgentComponent {
    val did = mutableListOf<String>()
    override val conference = "kotlinconf2026"
    private var input = ""
    override val uiState: StateFlow<ConferenceAgentComponent.UiState> = MutableStateFlow(
        ConferenceAgentComponent.UiState(listOf(Message.User("Help me plan"), Message.Agent(answer), Message.Ui(ui))),
    )

    override fun onSessionClicked(id: String) { did += "session $id" }
    override fun onSpeakerClicked(id: String) { did += "speaker $id" }
    override fun updateInputText(text: String) { input = text }
    override fun sendMessage() { did += "asks $input" }
    override fun restartChat() = Unit
    override fun downloadModel() = Unit
}
