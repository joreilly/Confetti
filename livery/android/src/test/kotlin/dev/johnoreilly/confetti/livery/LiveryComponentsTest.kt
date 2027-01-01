package dev.johnoreilly.confetti.livery

import android.content.Context
import dev.johnoreilly.confetti.sdui.SduiBindings
import dev.johnoreilly.confetti.testing.ComposeFixture
import dev.johnoreilly.confetti.testing.composeTest
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.ui.icons.MaterialSymbols
import dev.zacsweers.metro.Provider
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.analytics.AnalyticsEvent
import dev.johnoreilly.confetti.analytics.AnalyticsLogger
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.preview.johnOreillySpeaker
import dev.johnoreilly.confetti.preview.sessionDetails as mockSession
import dev.johnoreilly.confetti.ui.components.SessionHeaderModel
import dev.johnoreilly.confetti.ui.components.SpeakerHeaderModel
import dev.johnoreilly.confetti.ui.livery.LiveryEvents
import dev.johnoreilly.confetti.ui.livery.toSeed
import dev.johnoreilly.confetti.ui.livery.withHeadingFamily
import dev.johnoreilly.confetti.ui.livery.withThemePack
import ee.schimke.livery.client.Bindings
import ee.schimke.livery.protocol.NamedValue
import ee.schimke.livery.protocol.ThemeRoles
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.ui.livery.ConferenceSlot
import dev.johnoreilly.confetti.ui.livery.LiveryComponents
import dev.johnoreilly.confetti.ui.livery.LiveryStyling
import dev.johnoreilly.confetti.ui.livery.designTags
import dev.johnoreilly.confetti.ui.livery.toSessionCard
import dev.johnoreilly.confetti.ui.livery.toSpeakerCard
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.ui.livery.toSessionHeaderCard
import kotlinx.datetime.LocalDateTime
import okhttp3.OkHttpClient
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The preview's session, as an ordinary talk: its own id is the KotlinConf 2023 talk about Confetti,
 * which has a design made for it (ConfettiTalkDesigns).
 */
private val sessionDetails = mockSession.copy(id = "session-1")

/** 2027-10-31T00:00:00Z. */
private const val HALLOWEEN_2027 = 1_824_940_800_000L

/**
 * The conference components as the app's screens use them: the livery arm draws the bundled
 * catalogs (the base one where a conference has none), the native arm Confetti's own rows, both
 * tracked as the experiment's events, and the native arm never builds Livery.
 */
val LiveryComponentsTest by testSuite {
    robolectricTestSuite<LiveryComponentsTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
        },
    )
}

internal class LiveryComponentsTestContent : RobolectricTestSuiteContent({
    testFixture { LiveryComponentsTestFixture() } asContextForEach {
        /** The phone app's graph takes its components from [SduiBindings]: the sdui experiment's. */
        test("sduiBindingsProvideTheExperimentsComponents") {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val client = OkHttpClient()
            val noRepository = Provider<ConfettiRepository> { error("nothing asks the server yet") }
            val components = SduiBindings.conferenceComponents(
                context, client, analytics, SduiBindings.sduiArms(),
                liveryStyling = Provider { SduiBindings.liveryStyling(context, client, analytics, noRepository) },
                repository = noRepository,
            )
            assertTrue(components is SduiComponents)
            // No Remote Config value (no Firebase here): Livery draws, built only once a slot draws it.
            components as SduiComponents
            assertEquals(SduiExperiment.LIVERY, components.armFor("droidconlondon2025"))
            assertFalse(components.liveryStarted)
        }

        /** Remote Config's kill switch: the app's real components, with Livery never built. */
        composeTest("theKillSwitchNeverBuildsLivery") {
            val off = FirebaseSduiArms(config = { mapOf(FirebaseSduiArms.KILL_SWITCH to "false")[it] })
            val components = confettiComponents(
                ApplicationProvider.getApplicationContext(), OkHttpClient(), analytics, arms = off,
            )
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        for (conference in listOf("kotlinconf2026", "droidconlondon2025", "fosdem2025")) {
                            components.SessionCard(card(conference))
                        }
                    }
                }
            }
            compose.waitForIdle()
            assertEquals(3, nativeRows())
            assertEquals(0, compose.onAllNodes(liverySlot).fetchSemanticsNodes().size)
            assertFalse(components.liveryStarted)
        }

        /**
         * Remote Config changing `livery_enabled` after launch (a fetch activating mid-session) never
         * swaps the running app's UI: the app keeps drawing what it launched with, more cards and a
         * new screen included, and draws the new value from its next launch. Both ways: turned on,
         * and the kill switch turned off.
         */
        composeTest("aConfigChangeAfterLaunchAppliesFromTheNextLaunch") {
            val values = mutableMapOf(FirebaseSduiArms.KILL_SWITCH to "false")
            // One launch: the app's components, built once per process with Firebase's arms.
            fun launch() = confettiComponents(
                ApplicationProvider.getApplicationContext(), OkHttpClient(), analytics,
                arms = FirebaseSduiArms(config = { values[it] }, enabledByDefault = false),
            )
            var components by mutableStateOf(launch())
            var conferences by mutableStateOf(listOf("kotlinconf2026"))
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column { for (conference in conferences) components.SessionCard(card(conference)) }
                }
            }
            compose.waitForIdle()
            assertEquals(1, nativeRows())

            // Turned on after launch: this session stays native, even for cards and conferences new to it.
            values[FirebaseSduiArms.KILL_SWITCH] = "true"
            conferences = listOf("kotlinconf2026", "droidconlondon2025", "fosdem2025")
            compose.waitForIdle()
            assertEquals(3, nativeRows())
            assertEquals(0, compose.onAllNodes(liverySlot).fetchSemanticsNodes().size)
            assertFalse(components.liveryStarted)

            // The next launch draws Livery.
            components = launch()
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            assertEquals(0, nativeRows())

            // The kill switch after launch: this session keeps Livery…
            values[FirebaseSduiArms.KILL_SWITCH] = "false"
            conferences = listOf("droidconlondon2025", "fosdem2025")
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 2 }
            assertEquals(0, nativeRows())

            // …and the next launch is native, with Livery never built.
            components = launch()
            compose.waitForIdle()
            assertEquals(2, nativeRows())
            assertEquals(0, compose.onAllNodes(liverySlot).fetchSemanticsNodes().size)
            assertFalse(components.liveryStarted)
        }

        composeTest("nativeArmNeverBuildsLivery") {
            val components = SduiComponents(
                arms = { SduiExperiment.NATIVE },
                native = TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.NATIVE),
                livery = { error("the native arm must not build Livery") },
            )
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        for (conference in listOf("kotlinconf2026", "droidconlondon2025")) components.SessionCard(card(conference))
                        assertTrue(components.rememberPromo("home.feed", "droidconlondon2026", emptyMap()).isEmpty)
                    }
                }
            }
            compose.waitForIdle()
            assertEquals(2, nativeRows())
            compose.onAllNodesWithText(sessionDetails.title)[0].performClick()
            compose.waitForIdle()
            assertFalse(components.liveryStarted)
            val events = synchronized(logged) { logged.toList() }
            assertEquals(2, events.count { it.id == "livery_impression" })
            val tap = events.single { it.id == "livery_action" }
            assertEquals("open", tap.properties["action"])
            assertEquals(SduiExperiment.NATIVE, tap.properties["exp_${SduiExperiment.ID}"])
            assertEquals(SduiExperiment.NATIVE_DESIGN, tap.properties["design_id"])
        }

        /**
         * A conference the splash screen stopped waiting for draws Confetti's own rows until the next
         * launch, the ones already on screen included: one look, not one that changes as designs load.
         * Other conferences keep their designs. Its rows report under the livery arm, flagged
         * `fell_back`, so the experiment still counts the user in the arm they were assigned.
         */
        composeTest("aConferenceNotPreparedInTimeDrawsNativeForTheLaunch") {
            val components = SduiComponents(
                arms = { SduiExperiment.LIVERY },
                native = TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.NATIVE),
                livery = ::livery,
                fellBack = TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY, fellBack = true),
            )
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SessionCard(card("droidconlondon2025"))
                        components.SessionCard(card("kotlinconf2026"))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 2 }
            components.notPreparedInTime("droidconlondon2025")
            compose.waitForIdle()
            assertEquals(1, nativeRows())
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
            assertEquals(listOf("kotlinconf-session"), tags.map { it.substringAfterLast(':') })
            assertFalse(components.hasConferenceHeader("droidconlondon2025"))

            compose.onNode(hasText(sessionDetails.title) and !hasAnyAncestor(liverySlot)).performClick()
            compose.waitForIdle()
            val events = synchronized(logged) { logged.filter { it.properties["design_id"] == SduiExperiment.NATIVE_DESIGN } }
            val impression = events.single { it.id == "livery_impression" }
            val tap = events.single { it.id == "livery_action" }
            for (event in listOf(impression, tap)) {
                assertEquals("droidconlondon2025", event.properties["conference"])
                assertEquals(SduiExperiment.LIVERY, event.properties["exp_${SduiExperiment.ID}"])
                assertEquals("true", event.properties[SduiTracking.FELL_BACK])
            }
            // The designs the user saw before it fell back carry no flag.
            val designs = synchronized(logged) { logged.filter { it.properties["design_id"] != SduiExperiment.NATIVE_DESIGN } }
            assertTrue(designs.isNotEmpty())
            assertTrue(designs.none { SduiTracking.FELL_BACK in it.properties })
        }

        /** With no catalog yet, the livery arm builds Livery and draws Confetti's own rows. */
        /** Each conference draws its series' catalog, and one without a series (here Fosdem) the base. */
        composeTest("liveryArmDrawsEachConferencesCatalog") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SessionCard(card("kotlinconf2026"))
                        components.SessionCard(card("droidconlondon2025"))
                        components.SessionCard(card("fosdem2025"))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            assertTrue(components.liveryStarted)
            assertEquals(0, nativeRows())
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
            assertEquals(listOf("kotlinconf-session", "droidcon-session", "confetti-session"), tags.map { it.substringAfterLast(':') })
            // The templates' impressions, tagged with the arm, as the native arm's rows are.
            compose.waitUntil(timeoutMillis = 10_000) {
                synchronized(logged) { logged.filter { it.id == "livery_impression" }.map { it.properties["design_id"] }.toSet() } ==
                    setOf("kotlinconf-session", "droidcon-session", "confetti-session")
            }
            val impression = synchronized(logged) { logged.first { it.id == "livery_impression" } }
            assertEquals(SduiExperiment.LIVERY, impression.properties["exp_${SduiExperiment.ID}"])
            // Where each was served: the conference, its catalog, and that catalog's publish (the
            // bundled copy's serial is 0), beside the design and its template's hash.
            val byDesign = synchronized(logged) { logged.filter { it.id == "livery_impression" }.associateBy { it.properties["design_id"] } }
            for ((design, conference, catalog) in listOf(
                Triple("kotlinconf-session", "kotlinconf2026", "kotlinconf"),
                Triple("droidcon-session", "droidconlondon2025", "droidcon"),
                Triple("confetti-session", "fosdem2025", "confetti"),
            )) {
                val e = byDesign.getValue(design)
                assertEquals(conference, e.properties[LiveryEvents.CONFERENCE], design)
                assertEquals(catalog, e.properties[LiveryEvents.CATALOG], design)
                assertTrue(e.properties[LiveryEvents.SERIAL] is Long, design)
                assertEquals(12, (e.properties["template"] as String).length, design)
            }
        }

        /**
         * A conference with designs made for it in the base catalog (their audience, `conference=devfest*`)
         * draws them, by the conference fact every slot sends: no series, catalog or code of its own.
         */
        composeTest("aConferenceWithDesignsMadeForItDrawsThem") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SessionCard(card("devfestlyon2026"))
                        components.SessionCard(card("androidmakers2026"))
                        components.SessionCard(card("fosdem2025"))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }
            assertEquals(listOf("devfest-session", "androidmakers-session", "confetti-session"), tags.map { it.substringAfterLast(':') })
        }

        /**
         * The schedule grid's sessions draw the conference's design, in the template for the card's
         * height, and a tap on a card or one of its speakers opens that page.
         */
        composeTest("theScheduleGridDrawsTheConferencesCards") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            val opened = mutableListOf<String>()
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        for (conference in listOf("droidconlondon2025", "kotlinconf2026", "devfestlyon2026")) {
                            components.ScheduleCard(scheduleCard(conference, opened), Modifier.size(276.dp, 120.dp))
                        }
                        components.ScheduleCard(scheduleCard("fosdem2025", opened), Modifier.size(276.dp, 36.dp))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 4 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("droidcon", "kotlinconf", "devfest", "confetti").map { "$it-schedule-card" }, tags)
            assertEquals(0, nativeRows())
            // The shortest card is its title: the three tall ones name the speaker too.
            val speaker = sessionDetails.speakers.first().sessionSpeakerDetails
            assertEquals(3, compose.onAllNodes(hasContentDescription(speaker.name)).fetchSemanticsNodes().size)

            // The card's top edge: its speakers are at the bottom.
            compose.onAllNodes(liverySlot)[0].performTouchInput { click(topCenter + Offset(0f, 8f)) }
            compose.waitUntil(timeoutMillis = 10_000) { opened.isNotEmpty() }
            assertEquals(listOf("session ${sessionDetails.id}"), opened)
            compose.onAllNodes(hasContentDescription(speaker.name))[0].performClick()
            compose.waitUntil(timeoutMillis = 10_000) { opened.last() == "speaker ${speaker.id}" }
        }

        /**
         * The developer setting's override switches what an open screen draws, both ways, without a
         * restart: Remote Config says native, the override draws Livery, clearing it draws native again.
         */
        composeTest("theDeveloperOverrideSwitchesAnOpenScreen") {
            val components = SduiComponents(arms = DevOptionArms { SduiExperiment.NATIVE }, native = NativeComponents(), livery = ::livery)
            try {
                compose.setContent {
                    MaterialTheme(colorScheme = lightColorScheme()) { components.SessionCard(card("kotlinconf2026")) }
                }
                compose.waitForIdle()
                assertEquals(1, nativeRows())
                assertFalse(components.liveryStarted)

                Snapshot.withMutableSnapshot { ConfettiLiveryDevOptions.armOverride = true }
                compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 1 }
                assertEquals(0, nativeRows())

                Snapshot.withMutableSnapshot { ConfettiLiveryDevOptions.armOverride = null }
                compose.waitUntil(timeoutMillis = 10_000) { nativeRows() == 1 }
            } finally {
                ConfettiLiveryDevOptions.armOverride = null
            }
        }

        /**
         * A pull request's preview draws only the series its review published a catalog for: with
         * none served (here, nothing to fetch), every conference keeps the published components.
         */
        composeTest("aPreviewWithoutTheSeriesCatalogDrawsThePublishedOne") {
            val components = PreviewSwitchingComponents(published = NativeComponents(), forPullRequest = { livery() })
            try {
                ConfettiLiveryDevOptions.previewPullRequest = 2141
                compose.setContent {
                    MaterialTheme(colorScheme = lightColorScheme()) { components.SessionCard(card("kotlinconf2026")) }
                }
                compose.waitForIdle()
                assertEquals(1, nativeRows())
                assertEquals(0, compose.onAllNodes(liverySlot).fetchSemanticsNodes().size)
            } finally {
                ConfettiLiveryDevOptions.previewPullRequest = null
            }
        }

        /** Force refresh reports a line per catalog; with no templates URL there's nothing to fetch. */
        test("forceRefreshReportsEachCatalog") {
            val result = kotlinx.coroutines.runBlocking { livery().refreshDesigns() }
            val lines = result.lines()
            assertTrue(lines.any { it == "kotlinconf: no server to refresh from" })
            assertTrue(lines.any { it == "confetti: no server to refresh from" })
        }

        /**
         * A design's speakers are each their own tap target: tapping the second of two speakers
         * opens that speaker (`openSpeaker` with its `id`), not the session and not the first speaker.
         */
        composeTest("tappingASpeakerInADesignOpensThatSpeaker") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            val speakers = mutableListOf<String>()
            val sessions = mutableListOf<String>()
            val card = card("droidconlondon2025").let {
                SessionCardModel(
                    it.conference, it.session, it.now, false, true, null, emptyList(),
                    sessionSelected = { id -> sessions += id }, addBookmark = {}, removeBookmark = {}, onNavigateToSignIn = {},
                    speakerSelected = { id -> speakers += id },
                )
            }
            compose.setContent { MaterialTheme(colorScheme = lightColorScheme()) { components.SessionCard(card) } }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 1 }
            val second = sessionDetails.speakers[1].sessionSpeakerDetails
            // A button is read as the speaker's name, its photo and text together.
            val name = hasContentDescription(second.name) and hasAnyAncestor(liverySlot)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(name).performClick()
            compose.waitUntil(timeoutMillis = 10_000) { speakers.isNotEmpty() }
            assertEquals(listOf(second.id), speakers)
            assertEquals(emptyList<String>(), sessions)
        }

        /** A break draws its conference's break design, and the base catalog's where the conference has none. */
        composeTest("breaksDrawTheirConferencesBreakDesign") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            val coffee = sessionDetails.copy(id = "break-1", type = "break", title = "Coffee break", speakers = emptyList())
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SessionCard(card("kotlinconf2026", coffee))
                        components.SessionCard(card("fosdem2025", coffee))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 2 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("kotlinconf-break", "confetti-break"), tags)
        }

        /** The top bar's title draws its conference's title design, with the text it was given. */
        composeTest("theTopBarTitleDrawsTheConferencesTitleDesign") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            compose.setContent { MaterialTheme(colorScheme = lightColorScheme()) { components.TopBarTitle("droidconlondon2025", "droidcon London 2025") } }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 1 }
            assertEquals("droidcon-title", compose.onAllNodes(liverySlot).fetchSemanticsNodes().single().config[SemanticsProperties.TestTag].substringAfterLast(':'))
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("droidcon London 2025") and hasAnyAncestor(liverySlot)).fetchSemanticsNodes().isNotEmpty() }
        }

        /**
         * A slot Confetti draws nothing for (the header) never counts a native impression: native
         * impressions match the native rows on screen, whether or not the catalog has templates.
         */
        composeTest("anEmptyFallbackCountsNoImpression") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            compose.setContent {
                Column {
                    ConferenceSlot(styling, "droidconlondon2025", ConferenceCard(name = "droidcon London", dates = "29-30 Oct"), fallback = null)
                    ConferenceSlot(styling, "droidconlondon2025", sessionDetails.toSessionCard(live, isBookmarked = false), identity = "s1") {
                        BasicText("native row")
                    }
                }
            }
            // Either the session's template or its native row, once the slot has planned.
            compose.waitUntil(timeoutMillis = 10_000) { synchronized(logged) { logged.any { it.id == "livery_impression" } } }
            Thread.sleep(200)
            compose.waitForIdle()
            val nativeRows = compose.onAllNodesWithText("native row").fetchSemanticsNodes().size
            val nativeImpressions = synchronized(logged) {
                logged.count { it.id == "livery_impression" && it.properties["design_id"] == SduiExperiment.NATIVE_DESIGN }
            }
            assertEquals(nativeRows, nativeImpressions)
        }

        /** A row a lazy list reuses for another session reports that session's impression too. */
        composeTest("anImpressionPerSessionShown") {
            val native = TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.NATIVE)
            var session by mutableStateOf(sessionDetails)
            compose.setContent { native.SessionCard(card("kotlinconf2026", session)) }
            fun impressions() = synchronized(logged) { logged.count { it.id == "livery_impression" } }
            compose.waitUntil(timeoutMillis = 10_000) { impressions() == 1 }
            session = sessionDetails.copy(id = "another-session", title = "Another session")
            compose.waitForIdle()
            compose.waitUntil(timeoutMillis = 10_000) { impressions() == 2 }
        }

        /** A signed-out bookmark tap counts, as a design's `bookmark` action does. */
        composeTest("signedOutBookmarkTapsCount") {
            val native = TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.NATIVE)
            val signedOut = card("kotlinconf2026").let {
                SessionCardModel(it.conference, it.session, it.now, false, false, null, emptyList(), {}, {}, {}, {})
            }
            compose.setContent { MaterialTheme { native.SessionCard(signedOut) } }
            compose.onNodeWithContentDescription("add bookmark").performClick()
            compose.waitForIdle()
            val tap = synchronized(logged) { logged.single { it.id == "livery_action" } }
            assertEquals("bookmark", tap.properties["action"])
        }

        /**
         * A speaker page's header draws its conference's design (the base catalog's where it has no
         * catalog), and a link tapped in it opens that link.
         */

        /**
         * A speaker page's header is as tall as what's on it, not its document's capture height (sized
         * for the longest name, tagline and six links): a speaker with little to show leaves no empty
         * band between the header and their bio.
         */
        composeTest("aSpeakerHeaderIsAsTallAsItsContent") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            val short = johnOreillySpeaker.copy(tagline = null, socials = emptyList())
            val long = johnOreillySpeaker.copy(
                name = "A speaker name that runs to sixty characters, just to check!",
                tagline = "A job title and a company name that wraps over two lines and keeps on going on.",
                socials = (1..6).map { johnOreillySpeaker.socials[0].copy(name = "Twelve ch #$it", url = "https://example.com/$it") },
            )
            val conferences = listOf("fosdem2025", "droidconlondon2025", "kotlinconf2026")
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        conferences.forEach { conference ->
                            listOf(short, long).forEach { components.SpeakerHeader(SpeakerHeaderModel(conference, it, onPhotoClick = {}, onSocialLinkClicked = {})) }
                        }
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 2 * conferences.size }
            compose.waitForIdle()
            val heights = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') to it.size.height }
            heights.chunked(2).forEach { (shortOne, longOne) ->
                assertEquals(shortOne.first, longOne.first)
                assertTrue(shortOne.second < longOne.second * 3 / 4, "${shortOne.first}: ${shortOne.second}px short, ${longOne.second}px long")
            }
        }

        composeTest("speakerHeadersDrawEachConferencesDesign") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            val opened = mutableListOf<String>()
            fun header(conference: String) = SpeakerHeaderModel(conference, johnOreillySpeaker, onPhotoClick = {}, onSocialLinkClicked = { opened += it })
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SpeakerHeader(header("fosdem2025"))
                        components.SpeakerHeader(header("droidconlondon2025"))
                        components.SpeakerHeader(header("kotlinconf2026"))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("confetti-speaker-header", "droidcon-speaker-header", "kotlinconf-speaker-header"), tags)
            val github = hasText("GitHub") and hasAnyAncestor(liverySlot)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(github).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(github)[0].performClick()
            compose.waitUntil(timeoutMillis = 10_000) { opened.isNotEmpty() }
            assertEquals(listOf("https://github.com/joreilly"), opened)
        }

        /** A session page's header draws its conference's design, its room opening the venue. */
        composeTest("sessionHeadersDrawEachConferencesDesign") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            var venue = 0
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SessionHeader(SessionHeaderModel("fosdem2025", sessionDetails, onRoomClick = { venue++ }))
                        components.SessionHeader(SessionHeaderModel("droidconlondon2025", sessionDetails, onRoomClick = {}))
                        components.SessionHeader(SessionHeaderModel("kotlinconf2026", sessionDetails, onRoomClick = {}))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("confetti-session-header", "droidcon-session-header", "kotlinconf-session-header"), tags)
            // The base design's room: the first, it draws its room alone.
            val room = hasText(sessionDetails.room!!.name) and hasAnyAncestor(liverySlot)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(room).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodes(room)[0].performClick()
            compose.waitUntil(timeoutMillis = 10_000) { venue == 1 }
        }

        /**
         * A conference with a catalog of its own colours Confetti's own UI from its theme pack; any
         * other keeps the colour the server gives it.
         */
        composeTest("theConferenceThemeComesFromItsThemePack") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            var kotlinconf: Color? = null
            var fosdem: Color? = null
            compose.setContent {
                // Inspection mode: the theme's defaults (light).
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    components.ConferenceTheme("kotlinconf2026", "0xFF008000") { kotlinconf = MaterialTheme.colorScheme.primary }
                    components.ConferenceTheme("fosdem2025", "0xFF008000") { fosdem = MaterialTheme.colorScheme.primary }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { kotlinconf == Color(0xFF6B3CF0) }
            // Seeded from green, not Confetti's purple or KotlinConf's.
            val seeded = requireNotNull(fosdem)
            assertTrue(seeded.green > seeded.red && seeded.green > seeded.blue, "$seeded")
        }

        test("aThemePackLaysOnlyPairedRolesOverTheScheme") {
            val base = lightColorScheme()
            val pack = Bindings(mapOf(
                ThemeRoles.PRIMARY to NamedValue.Color(0xFF6B3CF0), ThemeRoles.ON_PRIMARY to NamedValue.Color(0xFFFFFFFF),
                ThemeRoles.SURFACE to NamedValue.Color(0xFFEDDEE8), ThemeRoles.SECONDARY to NamedValue.Color(0xFFB10FC9),
                ThemeRoles.ON_SURFACE to NamedValue.Color(0xFF19191C),
            ))
            val branded = base.withThemePack(pack)
            assertEquals(Color(0xFF6B3CF0), branded.primary)
            assertEquals(Color(0xFF19191C), branded.onBackground)
            // A pack's surface is a card's (what toLiveryTheme sends it from), not the page's; and its
            // secondary has no onSecondary, so the scheme's stays.
            assertEquals(Color(0xFFEDDEE8), branded.surfaceContainerHigh)
            assertEquals(base.surface, branded.surface)
            assertEquals(base.secondary, branded.secondary)
            assertEquals("0xFF6B3CF0", Color(0xFF6B3CF0).toSeed())
        }

        /** A section header draws its conference's design, the base catalog's where it has no catalog. */
        composeTest("sectionHeadersDrawEachConferencesDesign") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Column {
                        components.SectionHeader("fosdem2025", "10:30", MaterialSymbols.Schedule)
                        components.SectionHeader("droidconlondon2025", "11:00", MaterialSymbols.Schedule)
                        components.SectionHeader("kotlinconf2026", "11:30", MaterialSymbols.Schedule)
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 3 }
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("confetti-section", "droidcon-section", "kotlinconf-section"), tags)
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("10:30") and hasAnyAncestor(liverySlot)).fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("( 11:00 )") and hasAnyAncestor(liverySlot)).fetchSemanticsNodes().isNotEmpty() }
        }

        /** A conference whose catalog ships a face sets its headings in it; the base catalog ships none. */
        composeTest("headingsTakeTheSeriesFace") {
            val components = SduiComponents(arms = { SduiExperiment.LIVERY }, native = NativeComponents(), livery = ::livery)
            var kotlinconf: Typography? = null
            var fosdem: Typography? = null
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    components.ConferenceTheme("kotlinconf2026", null) { kotlinconf = MaterialTheme.typography }
                    components.ConferenceTheme("fosdem2025", null) { fosdem = MaterialTheme.typography }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { kotlinconf?.headlineMedium?.fontFamily != null }
            val type = requireNotNull(kotlinconf)
            // Headings only: body text stays the platform's.
            assertEquals(type.headlineMedium.fontFamily, type.titleSmall.fontFamily)
            assertEquals(Typography().bodyLarge.fontFamily, type.bodyLarge.fontFamily)
            assertEquals(Typography().headlineMedium.fontFamily, requireNotNull(fosdem).headlineMedium.fontFamily)
        }

        test("aHeadingFamilyLeavesSizesAndBodyTextAlone") {
            val base = Typography()
            val type = base.withHeadingFamily(FontFamily.Monospace)
            assertEquals(FontFamily.Monospace, type.displayLarge.fontFamily)
            assertEquals(FontFamily.Monospace, type.titleSmall.fontFamily)
            assertEquals(base.titleSmall.fontSize, type.titleSmall.fontSize)
            assertEquals(base.bodyMedium, type.bodyMedium)
            assertEquals(base.labelSmall, type.labelSmall)
        }

        composeTest("halloweenSeasonAppliesColoursShapesAndTypographyOnBaseConference") {
            // Inside halloween_2027 (2027-10-25..2027-11-02).
            val halloweenStyling = confettiLiveryStyling(
                context = ApplicationProvider.getApplicationContext(),
                httpClient = liveryHttpClient(OkHttpClient()),
                analytics = analytics,
                clock = ee.schimke.livery.client.Clock { HALLOWEEN_2027 },
                refresh = false,
            )
            val components = SduiComponents(
                arms = { SduiExperiment.LIVERY },
                native = NativeComponents(),
                livery = { LiveryComponents(halloweenStyling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY)) },
            )
            var scheme: androidx.compose.material3.ColorScheme? = null
            var shapes: androidx.compose.material3.Shapes? = null
            var type: Typography? = null
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    components.ConferenceTheme("fosdem2025", null) {
                        scheme = MaterialTheme.colorScheme
                        shapes = MaterialTheme.shapes
                        type = MaterialTheme.typography
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { type?.headlineMedium?.fontFamily == FontFamily.Serif }
            assertEquals(androidx.compose.ui.graphics.Color(0xFFDB4000), requireNotNull(scheme).primary)
            assertEquals(androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(4f)), requireNotNull(shapes).medium)
            assertEquals(FontFamily.Serif, requireNotNull(type).displayLarge.fontFamily)
            assertEquals(FontFamily.SansSerif, requireNotNull(type).bodyLarge.fontFamily)
        }

        composeTest("forcedSeasonActivatesHalloweenThemeAndSpookyCardsOutsideSeason") {
            // 2026-12-21T00:00:00Z — outside Halloween, forced on via Developer Settings.
            val devStyling = confettiLiveryStyling(
                context = ApplicationProvider.getApplicationContext(),
                httpClient = liveryHttpClient(OkHttpClient()),
                analytics = analytics,
                clock = ee.schimke.livery.client.Clock { 1797811200000L },
                refresh = false,
            )
            val components = SduiComponents(
                arms = { SduiExperiment.LIVERY },
                native = NativeComponents(),
                livery = { LiveryComponents(devStyling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY)) },
            )
            var type: Typography? = null
            try {
                dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions.forcedSeason = "halloween"
                compose.setContent {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        components.ConferenceTheme("fosdem2025", null) {
                            type = MaterialTheme.typography
                            components.SessionCard(card("fosdem2025"))
                        }
                    }
                }
                compose.waitUntil(timeoutMillis = 10_000) {
                    type?.headlineMedium?.fontFamily == FontFamily.Serif &&
                        compose.onAllNodesWithTag("livery:confetti/session@1:confetti-halloween-session").fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(FontFamily.Serif, requireNotNull(type).displayLarge.fontFamily)
            } finally {
                dev.johnoreilly.confetti.livery.ConfettiLiveryDevOptions.forcedSeason = null
            }
        }

        /** Opening a conference draws from what [LiveryComponents.prepare] readied: its theme never discards it. */
        composeTest("openingAConferenceKeepsItsPreparedDesigns") {
            val conference = "droidconlondon2025"
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            val components = componentsOf(styling)
            val repository = styling.catalog(conference)!!.repository
            kotlinx.coroutines.runBlocking { components.prepare(conference) }
            val prepared = repository.revision.value
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) { components.ConferenceTheme(conference, null) {} }
            }
            compose.waitForIdle()
            assertEquals(prepared, repository.revision.value)
        }

        /** A conference opened again starts in its brand's colours, not Confetti's for a frame. */
        composeTest("aConferenceOpenedAgainStartsInItsColours") {
            val components = livery()
            var open by mutableStateOf(true)
            val drawn = mutableListOf<androidx.compose.ui.graphics.Color>()
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    if (open) components.ConferenceTheme("droidconlondon2025", null) { drawn += MaterialTheme.colorScheme.primary }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { drawn.distinct().size == 2 }
            val brand = drawn.last()
            open = false
            compose.waitForIdle()
            drawn.clear()
            open = true
            compose.waitForIdle()
            assertEquals(listOf(brand), drawn.distinct())
        }

        /** The season's theme loads after the screen's first frame: it recolours the screen, keeping what it remembers. */
        composeTest("aSeasonalThemeRecoloursAScreenWithoutRebuildingIt") {
            val components = componentsOf(stylingAt(HALLOWEEN_2027))
            var built = 0
            var primary: androidx.compose.ui.graphics.Color? = null
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    components.ConferenceTheme("fosdem2025", null) {
                        androidx.compose.runtime.remember { built++ }
                        primary = MaterialTheme.colorScheme.primary
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { primary == androidx.compose.ui.graphics.Color(0xFFDB4000) }
            assertEquals(1, built)
        }

        /**
         * DevFest and Android Makers keep their own look in the season: packs for their audience, with no
         * values (`halloween-own-look-*`), stand in for Halloween's, so their screens match their cards.
         */
        composeTest("conferencesWithTheirOwnLookSitOutHalloween") {
            class Theme(val primary: androidx.compose.ui.graphics.Color, val shapes: androidx.compose.material3.Shapes, val heading: FontFamily?)
            val seed = "0xFF1A73E8"
            val conferences = listOf("devfestparis2027", "androidmakers2027", "fosdem2027")
            val components = componentsOf(stylingAt(HALLOWEEN_2027))
            val drawn = androidx.compose.runtime.mutableStateMapOf<String, Theme>()
            var usual: Theme? = null
            compose.setContent {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    @androidx.compose.runtime.Composable
                    fun theme() = Theme(MaterialTheme.colorScheme.primary, MaterialTheme.shapes, MaterialTheme.typography.headlineMedium.fontFamily)
                    NativeComponents().ConferenceTheme("fosdem2027", seed) { usual = theme() }
                    for (id in conferences) androidx.compose.runtime.key(id) { components.ConferenceTheme(id, seed) { drawn[id] = theme() } }
                }
            }
            // The last to open has its season's theme, so the ones before it have had time to take theirs.
            compose.waitUntil(timeoutMillis = 10_000) { drawn["fosdem2027"]?.heading == FontFamily.Serif }
            compose.waitForIdle()
            for (id in conferences.take(2)) {
                assertEquals(usual!!.primary, drawn.getValue(id).primary, id)
                assertEquals(usual!!.shapes, drawn.getValue(id).shapes, id)
                assertEquals(usual!!.heading, drawn.getValue(id).heading, id)
            }
        }

        test("availableSeasonalVariantsDiscoversHalloweenFromCatalog") {
            val discovered = kotlinx.coroutines.runBlocking { livery().availableSeasonalVariants() }
            assertEquals(listOf("halloween"), discovered)
        }

        /**
         * A card that appears after another like it has drawn (one scrolled in during a fling) draws
         * its design on its first frame, from the choice the first one made, never Confetti's row
         * for a frame while it plans.
         */
        composeTest("aCardScrolledInDrawsItsDesignOnItsFirstFrame") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            val components = SduiComponents(
                arms = { SduiExperiment.LIVERY }, native = NativeComponents(),
                livery = { LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY)) },
            )
            val next = sessionDetails.copy(id = "the-next-talk", title = "The next talk")
            var scrolled by mutableStateOf(false)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    // As the app's ConferenceTheme does: watch (and warm) the conference's catalog.
                    LaunchedEffect(Unit) { styling.catalog("droidconlondon2025")!!.watchDesigns() }
                    Column {
                        components.SessionCard(card("droidconlondon2025"))
                        if (scrolled) components.SessionCard(card("droidconlondon2025", next))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 1 }
            val json = next.toSessionCard(live, false).toJson()
            compose.waitUntil(timeoutMillis = 10_000) {
                styling.catalog("droidconlondon2025")!!.let { it.planNow(it.queries(SessionContract, next.designTags()), json, dark = false, app = null) } != null
            }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            Snapshot.withMutableSnapshot { scrolled = true }
            compose.mainClock.advanceTimeByFrame()
            assertEquals(0, compose.onAllNodes(hasText(next.title) and !hasAnyAncestor(liverySlot)).fetchSemanticsNodes().size, "Confetti's row drew first")
            fun drawn() = compose.onAllNodes(hasText(next.title) and hasAnyAncestor(liverySlot)).fetchSemanticsNodes().size
            // rc-players 4.21 composes the card more than once for its first frame, in one place.
            assertTrue(drawn() > 0, "Its design didn't draw")
            compose.mainClock.advanceTimeByFrame()
            assertEquals(1, drawn())
        }

        /**
         * A session page opened for the first time draws its header's design on its first frame: the
         * catalog prepared it, and chose it, while the agenda was open, and the agenda's card readied
         * it (Livery 0.38's warm guard: its crash-guard marker written ahead, so the header needs no
         * frame to write one). The test readies it too, to know when it's done.
         */
        composeTest("aSessionPageOpenedForTheFirstTimeDrawsItsHeaderOnItsFirstFrame") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            val components = SduiComponents(
                arms = { SduiExperiment.LIVERY }, native = NativeComponents(),
                livery = { LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY)) },
            )
            val conference = "droidconlondon2025"
            var opened by mutableStateOf(false)
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    // What the app's ConferenceTheme does for a conference's screens: watch (and warm) its catalog.
                    LaunchedEffect(Unit) { styling.catalog(conference)!!.watchDesigns(conference) }
                    if (opened) {
                        components.SessionHeader(SessionHeaderModel(conference, sessionDetails, onRoomClick = {}))
                    } else {
                        components.SessionCard(card(conference))
                    }
                }
            }
            compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(liverySlot).fetchSemanticsNodes().size == 1 }
            // The agenda's catalog has warmed: it knows the header's design before any page shows one.
            val header = sessionDetails.toSessionHeaderCard(roomLink = true).toJson()
            compose.waitUntil(timeoutMillis = 10_000) {
                styling.catalog(conference)!!.let { it.planNow(it.queries(SessionHeaderContract, sessionDetails.designTags(), conference = conference), header, dark = false, app = null) } != null
            }
            // What the card did as it showed, awaited here: the header readied, its marker written ahead.
            var warmed = false
            CoroutineScope(Dispatchers.IO).launch {
                styling.catalog(conference)!!.warmSessionHeader(conference, sessionDetails, dark = false, app = null)
                warmed = true
            }
            compose.waitUntil(timeoutMillis = 10_000) { warmed }
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            Snapshot.withMutableSnapshot { opened = true }
            compose.mainClock.advanceTimeByFrame()
            val tags = compose.onAllNodes(liverySlot).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].substringAfterLast(':') }
            assertEquals(listOf("droidcon-session-header"), tags)
        }

        /**
         * Preparing a conference (what the splash screen and the conference list wait for) chooses
         * and readies every design its screens draw, those made for one talk included: KotlinConf
         * 2026's opening keynote draws its own design on its first frame, and an ordinary talk the
         * conference's usual one.
         */
        test("preparingAConferenceKnowsEveryDesignBeforeItsScreensDraw") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            val conference = "kotlinconf2026"
            val components = LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY))
            val catalog = styling.catalog(conference)!!
            val keynote = sessionDetails.copy(id = "1148503", title = "Opening keynote")
            fun designFor(session: SessionDetails) = catalog.planNow(
                catalog.queries(SessionContract, session.designTags()), session.toSessionCard(live, false).toJson(), dark = false, app = null,
            )?.plan?.template?.entry?.designId
            assertEquals(null, designFor(keynote))
            kotlinx.coroutines.runBlocking { components.prepare(conference) }
            assertEquals("kotlinconf-session-keynote", designFor(keynote))
            assertEquals("kotlinconf-session", designFor(sessionDetails))
            // A session page's header too, before any page has opened.
            val header = sessionDetails.toSessionHeaderCard(roomLink = true).toJson()
            assertEquals(
                "kotlinconf-session-header",
                catalog.planNow(catalog.queries(SessionHeaderContract, sessionDetails.designTags()), header, dark = false, app = null)?.plan?.template?.entry?.designId,
            )
        }

        /**
         * A card made for one speaker or one talk is a design tagged with their id: the speaker's
         * slots ask for `speaker=<id>` first, as a session's ask for `session=<id>`, so John O'Reilly
         * draws his own card and everyone else the conference's; the talk about Confetti, its own.
         * The `form` fact every query carries leaves those choices as they were.
         */
        test("aSpeakerOrATalkWithADesignOfTheirOwnDrawsIt") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            assertEquals(ConferenceSeries.PHONE, styling.deviceFacts[ConferenceSeries.FORM_FACT])
            val components = LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY))
            // As the splash screen does: the conference's designs ready before its screens draw.
            fun prepare(conference: String) = kotlinx.coroutines.runBlocking { components.prepare(conference) }
            fun speakerDesign(conference: String, id: String): String? {
                prepare(conference)
                val catalog = styling.catalog(conference)!!
                val speaker = SpeakerDetails(
                    id = id, name = "A speaker", photoUrl = null, photoUrlThumbnail = null, tagline = "", company = "",
                    companyLogoUrl = "", city = "", bio = "", sessions = emptyList(), socials = emptyList(), __typename = "Speaker",
                )
                return catalog.planNow(
                    catalog.queries(SpeakerContract, listOf(mapOf(ConferenceSeries.SPEAKER_TAG to id)), conference = conference),
                    speaker.toSpeakerCard().toJson(), dark = false, app = null,
                )?.plan?.template?.entry?.designId
            }
            assertEquals("kotlinconf-speaker-creator", speakerDesign("kotlinconf2026", "0392772c-28d4-47f6-bd39-47d743fb4a81"))
            assertEquals("kotlinconf-speaker", speakerDesign("kotlinconf2026", "someone-else"))
            assertEquals("confetti-speaker-creator", speakerDesign("androidmakers2025", "0392772c-28d4-47f6-bd39-47d743fb4a81"))

            prepare("androidmakers2023")
            val catalog = styling.catalog("androidmakers2023")!!
            val talk = sessionDetails.copy(id = "450710")
            assertEquals(
                "androidmakers-session-confetti-talk",
                catalog.planNow(
                    catalog.queries(SessionContract, talk.designTags(), conference = "androidmakers2023"),
                    talk.toSessionCard(live, false).toJson(), dark = false, app = null,
                )?.plan?.template?.entry?.designId,
            )
        }

        /**
         * A catalog downloaded before the app was updated doesn't declare the inputs the update sends,
         * and Livery refuses a card with one: they're left out, so the card keeps its design.
         */
        test("aValueTheCatalogDoesNotDeclareIsLeftOut") {
            val styling = confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false)
            val catalog = styling.catalog("droidconlondon2025")!!
            val card = sessionDetails.toSessionCard(live, false, photos = true).toJson()
            val later = kotlinx.serialization.json.JsonObject(card + ("laterInput" to kotlinx.serialization.json.JsonPrimitive("x")))
            val queries = catalog.queries(SessionContract, emptyList())
            kotlinx.coroutines.runBlocking {
                assertTrue(catalog.planner.forAppData(queries, later) !is ee.schimke.livery.client.PlanResult.Ready)
                assertEquals(card, catalog.declared(SessionContract, later))
                assertTrue(catalog.planner.forAppData(queries, catalog.declared(SessionContract, later)) is ee.schimke.livery.client.PlanResult.Ready)
            }
            assertEquals(card, catalog.declaredNow(SessionContract, later))
        }
    }
})

private class LiveryComponentsTestFixture : ComposeFixture() {
    val live = LocalDateTime.parse("2023-04-13T14:10")
    val logged = mutableListOf<AnalyticsEvent>()
    val analytics = object : AnalyticsLogger {
        override fun logEvent(event: AnalyticsEvent) { synchronized(logged) { logged += event } }
    }

    fun livery() = LiveryComponents(
        confettiLiveryStyling(ApplicationProvider.getApplicationContext(), liveryHttpClient(OkHttpClient()), analytics, refresh = false),
        TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY),
    )

    fun stylingAt(nowEpochMs: Long) = confettiLiveryStyling(
        context = ApplicationProvider.getApplicationContext(), httpClient = liveryHttpClient(OkHttpClient()), analytics = analytics,
        clock = ee.schimke.livery.client.Clock { nowEpochMs }, refresh = false,
    )

    fun componentsOf(styling: LiveryStyling) =
        LiveryComponents(styling, TrackedNativeComponents(SduiTracking(analytics), SduiExperiment.LIVERY))

    fun card(conference: String, session: SessionDetails = sessionDetails) = SessionCardModel(
        conference = conference, session = session, now = live, isBookmarked = false, isLoggedIn = true,
        trackColor = null, tags = emptyList(), sessionSelected = {}, addBookmark = {}, removeBookmark = {}, onNavigateToSignIn = {},
    )

    fun scheduleCard(conference: String, opened: MutableList<String>) = ScheduleCardModel(
        conference = conference, session = sessionDetails, isBookmarked = false, isLoggedIn = true, trackColor = null,
        height = 160.dp, sessionSelected = { opened += "session $it" }, addBookmark = {}, removeBookmark = {},
        onNavigateToSignIn = {}, speakerSelected = { opened += "speaker $it" },
    )

    /** Confetti's own rows: the title as text outside any template. */
    fun nativeRows() =
        compose.onAllNodes(hasText(sessionDetails.title) and !hasAnyAncestor(liverySlot)).fetchSemanticsNodes().size

    /** A node a Livery template drew: LiveryHost tags each player `livery:<placement or contract>:<design>`. */
    val liverySlot = SemanticsMatcher("is a Livery slot") {
        it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("livery:") == true
    }
}
