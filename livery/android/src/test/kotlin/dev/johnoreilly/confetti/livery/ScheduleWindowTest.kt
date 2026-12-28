package dev.johnoreilly.confetti.livery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import de.infix.testBalloon.framework.core.JUnit4RulesContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.mainRoom
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.sessions.SessionListGridView
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/** A large conference's schedule grid holds the cards on screen and a few around them, not the whole day's. */
val ScheduleWindowTest by testSuite {
    robolectricTestSuite<ScheduleWindowTestContent>(
        "SDK 35",
        testConfig = TestConfig.robolectric {
            sdk = 35
            qualifiers = "w960dp-h600dp-mdpi"
        },
    )
}

internal class ScheduleWindowTestContent : RobolectricTestSuiteContent({
    testFixture { ScheduleWindowTestFixture() } asContextForEach {
        test("onlyCardsInOrNearViewAreComposed") {
            showGrid()
            assertScreenIsCovered(atMost = 40)
            assertTrue("0-0" in composed)
        }

        test("scrollingEitherWayComposesWhatComesIntoViewAndDropsTheRest") {
            showGrid()
            repeat(4) {
                swipe(Offset(-600f, 0f))
                assertScreenIsCovered(atMost = 48)
            }
            repeat(4) {
                swipe(Offset(0f, -300f))
                assertScreenIsCovered(atMost = 48)
            }
            assertTrue("0-0" !in composed)
            // And to the far corner, where there is nothing more to scroll to.
            repeat(20) { swipe(Offset(-800f, 0f)) }
            repeat(20) { swipe(Offset(0f, -380f)) }
            assertScreenIsCovered(atMost = 48)
            assertTrue("${ROOMS - 1}-${SLOTS - 1}" in composed)
        }

        test("pinchingKeepsTheScreenCovered") {
            showGrid()
            repeat(3) { swipe(Offset(-600f, 0f)) }
            repeat(3) { swipe(Offset(0f, -300f)) }
            pinch(from = Offset(50f, 40f), to = Offset(100f, 120f)) { assertScreenIsCovered(atMost = 48) }
            pinch(from = Offset(200f, 180f), to = Offset(40f, 40f)) { assertScreenIsCovered(atMost = 250) }
        }
    }
})

private const val ROOMS = 30
private const val SLOTS = 24

private class ScheduleWindowTestFixture : JUnit4RulesContext() {
    val compose = rule(createComposeRule())

    private val rooms = (0 until ROOMS).map { mainRoom.copy(id = "room$it", name = "Room $it") }

    /** Every room has a session in every half hour from 8:00. */
    private val day = (0 until SLOTS).flatMap { slot ->
        rooms.mapIndexed { room, details ->
            sessionDetails.copy(
                id = "$room-$slot",
                startsAt = time(slot),
                endsAt = time(slot + 1),
                room = sessionDetails.room!!.copy(name = details.name),
            )
        }
    }

    private fun time(slot: Int) = LocalDateTime(2023, 4, 13, 8 + slot / 2, slot % 2 * 30)

    val composed = mutableSetOf<String>()

    private val components = object : NativeComponents() {
        @Composable
        override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) {
            DisposableEffect(card.session.id) {
                composed += card.session.id
                onDispose { composed -= card.session.id }
            }
            Box(modifier.testTag(card.session.id))
        }
    }

    fun showGrid() = compose.setContent {
        Box(Modifier.requiredSize(960.dp, 600.dp).testTag("grid")) {
            ComponentsPreview(components) {
                SessionListGridView(
                    uiState = sessionsSuccessState.copy(
                        rooms = rooms,
                        sessionsByStartTimeList = listOf(day.groupBy { it.startsAt.toString() }),
                    ),
                    sessionSelected = {}, addBookmark = {}, removeBookmark = {},
                    onNavigateToSignIn = {}, isLoggedIn = true, onRefresh = {}, onTrackSelectionChanged = {}, speakerSelected = {},
                )
            }
        }
    }

    /** The composed cards must include each one that belongs on screen, worked out from any one card's place. */
    fun assertScreenIsCovered(atMost: Int) {
        compose.waitForIdle()
        assertTrue("composed ${composed.size} of ${day.size}", composed.size in 1..atMost)
        val (room, slot) = composed.first().split("-").map { it.toInt() }
        val card = compose.onNodeWithTag("$room-$slot").getUnclippedBoundsInRoot()
        val width = card.width + 4.dp
        val height = card.height + 4.dp
        val missing = day.map { it.id }.filter { id ->
            val (r, s) = id.split("-").map { it.toInt() }
            val left = card.left + width * (r - room)
            val top = card.top + height * (s - slot)
            // The time axis is to the left of the grid, and the days and the rooms above it.
            left < 960.dp && left + width > 66.dp && top < 600.dp && top + height > 170.dp
        } - composed
        assertEquals(emptyList<String>(), missing)
    }

    fun swipe(by: Offset) = compose.onNodeWithTag("grid").performTouchInput {
        val from = Offset(500f, 400f) - by / 2f
        down(from)
        for (step in 1..8) moveTo(from + by * (step / 8f))
        up()
    }

    fun pinch(from: Offset, to: Offset, atEachStep: () -> Unit) {
        val center = Offset(500f, 400f)
        val grid = compose.onNodeWithTag("grid")
        grid.performTouchInput {
            down(0, center - from)
            down(1, center + from)
        }
        for (step in 1..10) {
            val reach = from + (to - from) * (step / 10f)
            grid.performTouchInput {
                updatePointerTo(0, center - reach)
                updatePointerTo(1, center + reach)
                move()
            }
            atEachStep()
        }
        grid.performTouchInput {
            up(0)
            up(1)
        }
        atEachStep()
    }
}
