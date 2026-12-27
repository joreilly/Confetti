package dev.johnoreilly.confetti.livery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.sessionDetails
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.components.NativeComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.sessions.SessionListGridView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pinching the schedule grid: which way the fingers lie says what zooms. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h600dp-mdpi")
class ScheduleZoomTest {
    @get:Rule val compose = createComposeRule()


    /** Cards that are only a box, so what is measured is the grid. */
    private val components = object : NativeComponents() {
        @Composable
        override fun ScheduleCard(card: ScheduleCardModel, modifier: Modifier) = Box(modifier.testTag(card.session.id))
    }

    private fun showGrid() = compose.setContent {
        Box(Modifier.requiredSize(960.dp, 600.dp).testTag("grid")) {
            ComponentsPreview(components) {
                SessionListGridView(
                    uiState = sessionsSuccessState, sessionSelected = {}, addBookmark = {}, removeBookmark = {},
                    onNavigateToSignIn = {}, isLoggedIn = true, onRefresh = {}, onTrackSelectionChanged = {}, speakerSelected = {},
                )
            }
        }
    }

    private fun card(): DpRect = compose.onNodeWithTag(sessionDetails.id).getUnclippedBoundsInRoot()

    private fun pinch(center: Offset, from: Offset, to: Offset) = compose.onNodeWithTag("grid").performTouchInput {
        down(0, center - from)
        down(1, center + from)
        for (step in 1..10) {
            val reach = from + (to - from) * (step / 10f)
            updatePointerTo(0, center - reach)
            updatePointerTo(1, center + reach)
            move()
        }
        up(0)
        up(1)
    }

    @Test fun fingersSideBySideZoomTheRoomColumns() {
        showGrid()
        val before = card()
        pinch(Offset(500f, 300f), from = Offset(50f, 0f), to = Offset(75f, 0f))
        val after = card()
        assertEquals((before.width + 4.dp).value * 1.5f, (after.width + 4.dp).value, 1.5f)
        assertEquals(before.height.value, after.height.value, 1f)
    }

    @Test fun fingersOneAboveTheOtherZoomTheTimeRows() {
        showGrid()
        val before = card()
        pinch(Offset(500f, 300f), from = Offset(0f, 50f), to = Offset(0f, 100f))
        val after = card()
        assertEquals((before.height + 4.dp).value * 2f, (after.height + 4.dp).value, 1.5f)
        assertEquals(before.width.value, after.width.value, 1f)
    }

    @Test fun fingersAtASlantZoomBothAndTheCardUnderThemStays() {
        showGrid()
        // A point on the card, a third of the way in, that has room to scroll to.
        val center = Offset(250f, 220f)
        val before = card()
        val place = before.at(center)
        pinch(center, from = Offset(40f, 40f), to = Offset(80f, 80f))
        val after = card()
        assertEquals((before.width + 4.dp).value * 2f, (after.width + 4.dp).value, 1.5f)
        assertEquals((before.height + 4.dp).value * 2f, (after.height + 4.dp).value, 1.5f)
        assertEquals(place.x, after.at(center).x, 0.005f)
        assertEquals(place.y, after.at(center).y, 0.005f)
    }

    @Test fun pinchingInStopsAtTheSmallestCards() {
        showGrid()
        val before = card()
        pinch(Offset(500f, 300f), from = Offset(150f, 150f), to = Offset(20f, 20f))
        val after = card()
        assertEquals((before.width + 4.dp).value * 0.4f, (after.width + 4.dp).value, 1.5f)
        assertEquals((before.height + 4.dp).value * 0.5f, (after.height + 4.dp).value, 1.5f)
    }

    /** Where [point] falls on the card and the gap around it, from 0 to 1 each way. */
    private fun DpRect.at(point: Offset) =
        Offset((point.x - left.value + 2) / (width.value + 4), (point.y - top.value + 2) / (height.value + 4))
}
