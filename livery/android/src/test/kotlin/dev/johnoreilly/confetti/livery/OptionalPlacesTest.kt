package dev.johnoreilly.confetti.livery

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import dev.johnoreilly.confetti.ui.sessions.SessionDetailViewShared
import dev.johnoreilly.confetti.ui.sessions.SessionListView
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.PlacementAnswer
import ee.schimke.livery.client.PlacementAsk
import ee.schimke.livery.client.PlacementServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The home and session screens' optional places, with the bundled catalog's own rules: whether to ask
 * the server at all, the card it answers, and how often that shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OptionalPlacesTest {
    @get:Rule val compose = createComposeRule()

    private var now = 1_800_000_000_000L
    private val asked = CopyOnWriteArrayList<Pair<String, PlacementAsk>>()
    /** Holds the server's answers until it completes. */
    private var gate = CompletableDeferred(Unit)
    private var answer: (PlacementAsk) -> PlacementAnswer? = { ask ->
        when {
            ask.placement == "home.feed" -> notice("lunch", "ROOM CHANGE", "Lunch is in the atrium today", "The canteen is closed. Coffee stays on every floor.")
            ask.params["session"] == "talk-1" -> notice("slides", "SLIDES", "The slides are up", "The speaker has shared the slides and the sample code.")
            else -> null
        }
    }

    /** What the server sends: see `TestDataSource` in the backend. */
    private fun notice(id: String, label: String, title: String, text: String) = PlacementAnswer(
        id, "confetti.notice",
        Json.parseToJsonElement(
            """{"label":"$label","title":"$title","text":"$text","link":{"label":"Read more","url":"https://confetti-app.dev"}}""",
        ).jsonObject,
        revision = 1,
    )

    /** One launch of the app: what it kept on disk is there for the next. */
    private fun launch(conference: String) = LiveryComponents(
        confettiLiveryStyling(
            ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), refresh = false, clock = Clock { now },
            placementServer = { c -> PlacementServer { ask -> asked += c to ask; gate.await(); answer(ask) } },
        ),
        TrackedNativeComponents(SduiTracking(AnalyticsLogger.None), SduiExperiment.LIVERY),
    ).also { runBlocking { it.prepare(conference) } }

    /** Null shows nothing, as between two screens. */
    private var screen by mutableStateOf<(@Composable () -> Unit)?>(null)

    private fun show() = compose.setContent {
        MaterialTheme(colorScheme = lightColorScheme()) {
            Surface(Modifier.fillMaxSize()) { Box { screen?.invoke() } }
        }
    }

    /** The conference's theme without the user's settings, as in a preview; the screen itself as in the app. */
    @Composable
    private fun Themed(components: LiveryComponents, conference: String, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            components.ConferenceTheme(conference, null) {
                CompositionLocalProvider(LocalInspectionMode provides false, content = content)
            }
        }
    }

    private fun home(components: LiveryComponents, conference: String): @Composable () -> Unit = {
        Themed(components, conference) {
            with(components) {
                SessionListView(
                    uiState = sessionsSuccessState.copy(conference = conference),
                    sessionSelected = {}, addBookmark = {}, removeBookmark = {}, onRefresh = {}, onNavigateToSignIn = {},
                    onTrackSelectionChanged = {}, isLoggedIn = false,
                )
            }
        }
    }

    private fun talk(components: LiveryComponents, conference: String, id: String): @Composable () -> Unit = {
        Themed(components, conference) {
            with(components) { SessionDetailViewShared(conference, sessionDetails.copy(id = id), onSpeakerClick = {}) }
        }
    }

    private val card = SemanticsMatcher("a promotion's card") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true &&
            node.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("-promo") == true
    }

    private fun cards() = compose.onAllNodes(card).fetchSemanticsNodes().size

    private fun waitForCard() = waitFor { cards() == 1 }

    /** Lets the screen, and what it reads from disk, get on with it until [condition] holds. */
    private fun waitFor(condition: () -> Boolean) = compose.waitUntil(10_000) { compose.waitForIdle(); condition() }

    /** Keeps the picture when `CONFETTI_PICTURES` names a folder. */
    private fun picture(name: String) {
        compose.waitForIdle()
        val folder = System.getenv("CONFETTI_PICTURES") ?: return
        File(folder).mkdirs()
        File(folder, "$name.png").outputStream().use { compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theHomeScreenShowsTheServersCard() {
        show()
        screen = home(launch("test"), "test")
        waitForCard()
        picture("home")
        assertEquals(listOf("test" to "home.feed"), asked.map { (c, ask) -> c to ask.placement })
        // At the top of the agenda, though it came after the talks were drawn.
        assertTrue(compose.onNode(card).getUnclippedBoundsInRoot().top >= 0.dp)
    }

    @Test fun aTalksPageShowsItsOwnCard() {
        show()
        screen = talk(launch("test"), "test", "talk-1")
        waitForCard()
        picture("talk")
        assertEquals(mapOf("session" to "talk-1"), asked.single().second.params)
    }

    @Test fun aTalkWithNoCardMakesNoRoomAndAsksOnce() {
        val components = launch("test")
        show()
        screen = talk(components, "test", "talk-2")
        waitFor { asked.size == 1 }
        compose.waitForIdle()
        assertEquals(0, cards())
        // "Nothing" is an answer: opening the page again asks nothing.
        screen = null
        compose.waitForIdle()
        screen = talk(components, "test", "talk-2")
        compose.waitForIdle()
        assertEquals(1, asked.size)
    }

    @Test fun otherConferencesNeverAsk() {
        val components = launch("fosdem2025")
        show()
        screen = home(components, "fosdem2025")
        compose.waitForIdle()
        screen = talk(components, "fosdem2025", "talk-1")
        compose.waitForIdle()
        assertEquals(0, cards())
        assertEquals(0, asked.size)
    }

    @Test fun aCardShowsThreeTimesAcrossLaunches() {
        show()
        repeat(3) {
            screen = home(launch("test"), "test")
            waitForCard()
            // Seen, so counted, before the reader leaves.
            waitFor { File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "livery/confetti/slots").listFiles().orEmpty().sumOf { f -> "ask:home-cards:lunch".toRegex().findAll(f.readText()).count() } >= it + 1 }
            screen = null
            compose.waitForIdle()
            now += 3_600_000
        }
        asked.clear()
        screen = home(launch("test"), "test")
        waitFor { asked.isNotEmpty() }
        compose.waitForIdle()
        assertEquals(0, cards())
    }

    @Test fun aDismissedCardLeavesNoRoom() {
        show()
        screen = home(launch("test"), "test")
        waitForCard()
        compose.onNode(hasText("✕")).performClick()
        waitFor { cards() == 0 }
    }

    @Test fun aServerThatDoesNotAnswerLeavesTheScreenAsItWas() {
        answer = { error("offline") }
        show()
        screen = home(launch("test"), "test")
        waitFor { asked.isNotEmpty() }
        compose.waitForIdle()
        assertEquals(0, cards())
    }

    /** A card that arrives while someone reads further down doesn't move what they are reading. */
    @Test fun aLateCardDoesNotMoveTheAgenda() {
        gate = CompletableDeferred()
        show()
        screen = home(launch("test"), "test")
        waitFor { asked.isNotEmpty() && tops().isNotEmpty() }
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.5f) }
        compose.waitForIdle()
        val before = tops()
        gate.complete(Unit)
        compose.waitForIdle()
        compose.waitForIdle()
        assertEquals(before, tops())
        // It is above, for when they scroll back.
        compose.onRoot().performTouchInput { swipeDown(startY = height * 0.4f, endY = height * 0.9f) }
        waitForCard()
    }

    private fun tops() = compose.onAllNodes(SemanticsMatcher("a talk's card") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.endsWith("-session") == true
    }).fetchSemanticsNodes().map { it.positionInRoot.y }
}
