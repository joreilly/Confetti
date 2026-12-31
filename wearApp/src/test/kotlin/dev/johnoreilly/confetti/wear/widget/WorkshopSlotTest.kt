package dev.johnoreilly.confetti.wear.widget

import dev.johnoreilly.confetti.wear.complication.Previews
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkshopSlotTest {
    private fun at(time: String) = LocalDateTime.parse("2026-05-21T$time")

    @Test fun anEarlyWorkshopDoesNotBecomeCurrentAgainDuringBreaks() {
        val workshop = Previews.sessions.first().copy(
            id = "workshop", startsAt = at("08:00"), endsAt = at("18:00"),
        )
        val slots = TimeSlots.of(Previews.sessions + workshop)

        assertEquals(at("08:00"), slots.at(at("08:30"), 0)!!.slot.start)
        assertEquals(at("09:00"), slots.at(at("09:30"), 0)!!.slot.start)
        val duringBreak = slots.at(at("10:05"), 0)!!
        assertEquals(at("10:15"), duringBreak.slot.start)
        assertEquals(SlotLabel.Next, duringBreak.label)
        assertEquals(SlotLabel.Earlier, slots.at(at("10:05"), -2)!!.label)
    }
}
