package dev.johnoreilly.confetti.wear.widget

import dev.johnoreilly.confetti.wear.complication.Previews
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The agenda's slots as the Now/Next widget steps through them, and the countdown's phases. */
class TimeSlotsTest {
    private val slots = TimeSlots.of(Previews.sessions)
    private fun at(time: String) = LocalDateTime.parse("2026-05-21T$time")

    @Test fun groupsSessionsByStart() {
        assertEquals(listOf(at("09:00"), at("10:15"), at("11:15")), slots.slots.map { it.start })
        assertEquals(3, slots.slots[1].sessions.size)
    }

    @Test fun currentIsTheRunningSlotElseTheNextElseTheLast() {
        assertEquals(0, slots.currentIndex(at("08:00")))  // nothing yet: the first
        assertEquals(0, slots.currentIndex(at("09:30")))  // the keynote is on
        assertEquals(1, slots.currentIndex(at("10:05")))  // the break: what's next
        assertEquals(1, slots.currentIndex(at("10:20")))
        assertEquals(2, slots.currentIndex(at("18:00")))  // all over: the last
    }

    @Test fun stepsAreClampedToTheAgenda() {
        val now = at("10:20")
        assertEquals(SlotLabel.Now, slots.at(now, 0)!!.label)
        assertEquals(SlotLabel.Earlier, slots.at(now, -1)!!.label)
        assertEquals(SlotLabel.Next, slots.at(now, 1)!!.label)
        assertEquals(0, slots.at(now, -5)!!.index)
        val last = slots.at(now, +5)!!
        assertEquals(2, last.index)
        assertTrue(last.hasPrevious)
        assertFalse(last.hasNext)
    }

    @Test fun laterSlotsAreLabelledLater() {
        assertEquals(SlotLabel.Next, slots.at(at("08:00"), 0)!!.label)
        assertEquals(SlotLabel.Later, slots.at(at("08:00"), 1)!!.label)
    }

    @Test fun anAllDaySessionDoesNotHoldItsSlotOpen() {
        val allDay = Previews.sessions.first().copy(
            id = "x", startsAt = at("09:00"), endsAt = at("18:00"),
        )
        val withAllDay = TimeSlots.of(Previews.sessions + allDay)
        assertEquals(at("10:00"), withAllDay.slots.first().end)
    }

    @Test fun emptyAgendaHasNoSlot() {
        assertNull(TimeSlots(emptyList()).at(at("10:00"), 0))
    }

    @Test fun nextBoundaryIsTheNearestStartOrEnd() {
        assertEquals(at("11:00"), WidgetRefreshWorker.nextBoundary(slots, at("10:20")))
        assertEquals(at("10:15"), WidgetRefreshWorker.nextBoundary(slots, at("10:00")))
        assertNull(WidgetRefreshWorker.nextBoundary(slots, at("13:00")))
    }

    @Test fun phases() {
        val days = listOf(LocalDate.parse("2026-05-21"), LocalDate.parse("2026-05-22"))
        assertEquals(ConferencePhase.Before(12), ConferencePhase.of(days, LocalDate.parse("2026-05-09")))
        assertEquals(ConferencePhase.During(1, 2), ConferencePhase.of(days, LocalDate.parse("2026-05-21")))
        assertEquals(ConferencePhase.During(2, 2), ConferencePhase.of(days, LocalDate.parse("2026-05-22")))
        assertEquals(ConferencePhase.After, ConferencePhase.of(days, LocalDate.parse("2026-05-23")))
        assertNull(ConferencePhase.of(emptyList(), LocalDate.parse("2026-05-23")))
    }

    @Test fun countdownText() {
        assertEquals("KotlinConf" to "in 12 days", CountdownWidget.countdownText("KotlinConf", ConferencePhase.Before(12)))
        assertEquals("KotlinConf" to "Tomorrow", CountdownWidget.countdownText("KotlinConf", ConferencePhase.Before(1)))
        assertEquals("KotlinConf" to "Day 2 of 3", CountdownWidget.countdownText("KotlinConf", ConferencePhase.During(2, 3)))
    }
}
