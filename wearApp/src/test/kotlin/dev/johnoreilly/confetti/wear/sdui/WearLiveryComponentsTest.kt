package dev.johnoreilly.confetti.wear.sdui

import android.app.Application
import dev.johnoreilly.confetti.testing.ComposeFixture
import dev.johnoreilly.confetti.testing.composeTest
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.livery.SessionContract
import dev.johnoreilly.confetti.livery.SduiTracking
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.foundation.text.BasicText
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.livery.SduiExperiment
import dev.johnoreilly.confetti.livery.SectionCard
import dev.johnoreilly.confetti.livery.SectionContract
import dev.johnoreilly.confetti.livery.confettiLiveryStyling
import dev.johnoreilly.confetti.livery.liveryHttpClient
import dev.johnoreilly.confetti.preview.johnOreillySpeaker
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.wear.components.NativeWearComponents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * The Wear sdui build's components over the bundled catalogs: each conference's Wear variants
 * (`device=wear`, drawn with Wear's Remote Material 3) on the watch, never its phone designs, and
 * Confetti's own composables where a series has none. A plain Application: the graph and Firebase
 * are the app's, not what's under test.
 */
val WearLiveryComponentsTest by testSuite {
    robolectricTestSuite<WearLiveryComponentsTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            application = Application::class
        },
    )
}

internal class WearLiveryComponentsTestContent : RobolectricTestSuiteContent({
    testFixture { WearLiveryComponentsTestFixture() } asContextForEach {
        /** Each series' Wear session card, and the base catalog's for a conference with no series. */
        composeTest("sessionCardsDrawEachSeriesWearVariant") {
            val components = livery()
            compose.setContent {
                Column {
                    for (conference in listOf("droidconlondon2025", "kotlinconf2026", "fosdem2025")) {
                        components.SessionCard(conference, sessionDetails, now, false, {}, {}, Modifier.fillMaxWidth()) { BasicText("native") }
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { designs().size == 3 }
            assertEquals(listOf("droidcon-session-wear", "kotlinconf-session-wear", "confetti-session-wear"), designs())
        }

        /** The star in a Wear card is the bookmark: the card's own tap still opens the session. */
        composeTest("theStarTogglesTheBookmark") {
            val components = livery()
            var toggles = 0
            var opens = 0
            compose.setContent {
                components.SessionCard("droidconlondon2025", sessionDetails, now, false, { opens++ }, { toggles++ }, Modifier.fillMaxWidth()) { BasicText("native") }
            }
            val star = hasText("☆") and hasAnyAncestor(liverySlot)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(star).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(star).performClick()
            compose.waitUntil(timeoutMillis = 10_000) { toggles == 1 }
            assertEquals(0, opens)
        }

        /** Every Wear slot draws its series' Wear design. */
        composeTest("everySlotDrawsItsWearDesign") {
            val components = livery()
            compose.setContent {
                Column {
                    components.SectionHeader("kotlinconf2026", "10:30", Modifier.fillMaxWidth()) { BasicText("native") }
                    components.SessionHeader("kotlinconf2026", sessionDetails, Modifier.fillMaxWidth()) { BasicText("native") }
                    components.SpeakerHeader("kotlinconf2026", johnOreillySpeaker, Modifier.fillMaxWidth()) { BasicText("native") }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { designs().size == 3 }
            assertEquals(listOf("kotlinconf-section-wear", "kotlinconf-session-header-wear", "kotlinconf-speaker-header-wear"), designs())
        }

        /**
         * A prepared conference (what opening its home waits for) plans its Wear slots from memory, so
         * they draw their designs on their first frame, not Confetti's own while they're chosen.
         */
        test("aPreparedConferencePlansItsWearSlotsFromMemory") {
            val styling = styling()
            val components = livery(styling)
            val catalog = styling.catalog("kotlinconf2026")!!
            val queries = catalog.queries(SectionContract, listOf(mapOf("device" to "wear")), seriesDefault = false)
            fun planNow() = catalog.planNow(queries, SectionCard("10:30").toJson(), dark = true, app = null)

            assertNull(planNow())
            runBlocking { components.prepare("kotlinconf2026") }
            assertEquals("kotlinconf-section-wear", planNow()?.plan?.template?.entry?.designId)
        }

        /**
         * A conference in the native arm draws Confetti's own, never builds Livery, and reports its
         * cards as the experiment's events under the native arm, as the phone's do.
         */
        composeTest("theNativeArmNeverBuildsLivery") {
            val logged = mutableListOf<AnalyticsEvent>()
            val analytics = object : AnalyticsLogger {
                override fun logEvent(event: AnalyticsEvent) { synchronized(logged) { logged += event } }
            }
            val components = WearSduiComponents(
                arms = { SduiExperiment.NATIVE },
                native = TrackedNativeWearComponents(SduiTracking(analytics), SduiExperiment.NATIVE),
            ) {
                error("the native arm must not build Livery")
            }
            compose.setContent {
                components.SessionCard("droidconlondon2025", sessionDetails, now, false, {}, {}, Modifier.fillMaxWidth()) { tracker ->
                    BasicText("native", Modifier.clickable { tracker.action(SessionContract.open) })
                }
            }
            compose.waitForIdle()
            assertEquals(1, compose.onAllNodes(hasText("native")).fetchSemanticsNodes().size)
            compose.onNode(hasText("native")).performClick()
            compose.waitForIdle()
            assertFalse(components.liveryStarted)

            val events = synchronized(logged) { logged.toList() }
            assertEquals(listOf("livery_impression", "livery_action"), events.map { it.id })
            for (event in events) {
                assertEquals(SduiExperiment.NATIVE_DESIGN, event.properties["design_id"])
                assertEquals(SduiExperiment.NATIVE, event.properties["exp_${SduiExperiment.ID}"])
                assertFalse(SduiTracking.FELL_BACK in event.properties)
            }
        }

        /**
         * A conference whose designs weren't ready when the app stopped waiting draws Confetti's own
         * card until the next start, one already drawn in its design included, while other conferences
         * keep theirs. Its card reports under the livery arm, flagged `fell_back`.
         */
        composeTest("aConferenceNotPreparedInTimeDrawsNativeFlaggedFellBack") {
            val logged = mutableListOf<AnalyticsEvent>()
            val analytics = object : AnalyticsLogger {
                override fun logEvent(event: AnalyticsEvent) { synchronized(logged) { logged += event } }
            }
            val components = WearSduiComponents(
                arms = { SduiExperiment.LIVERY },
                native = NativeWearComponents,
                fellBack = TrackedNativeWearComponents(SduiTracking(analytics), SduiExperiment.LIVERY, fellBack = true),
            ) { livery() }
            compose.setContent {
                Column {
                    for (conference in listOf("droidconlondon2025", "kotlinconf2026")) {
                        components.SessionCard(conference, sessionDetails, now, false, {}, {}, Modifier.fillMaxWidth()) { tracker ->
                            BasicText("native", Modifier.clickable { tracker.action(SessionContract.open) })
                        }
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { designs().size == 2 }
            components.notPreparedInTime("droidconlondon2025")
            compose.waitForIdle()
            assertEquals(listOf("kotlinconf-session-wear"), designs())
            compose.onNode(hasText("native")).performClick()
            compose.waitForIdle()

            val events = synchronized(logged) { logged.toList() }
            assertEquals(listOf("livery_impression", "livery_action"), events.map { it.id })
            for (event in events) {
                assertEquals("droidconlondon2025", event.properties["conference"])
                assertEquals(SduiExperiment.NATIVE_DESIGN, event.properties["design_id"])
                assertEquals(SduiExperiment.LIVERY, event.properties["exp_${SduiExperiment.ID}"])
                assertEquals("true", event.properties[SduiTracking.FELL_BACK])
            }
            assertEquals("open", events.last().properties["action"])
        }
    }
})

private class WearLiveryComponentsTestFixture : ComposeFixture() {
    val now = LocalDateTime.parse("2023-04-13T14:10")

    fun styling() =
        confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), refresh = false)

    fun livery(styling: LiveryStyling = styling()) = WearLiveryComponents(
        styling,
        native = NativeWearComponents,
        scope = CoroutineScope(SupervisorJob()),
    )

    /** A node a Livery template drew: LiveryHost tags each player `livery:<contract>:<design>`. */
    val liverySlot = SemanticsMatcher("is a Livery slot") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true
    }

    fun designs() = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
}
