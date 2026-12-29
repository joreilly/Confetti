package dev.johnoreilly.confetti.wear.widget

import androidx.annotation.StringRes
import dev.johnoreilly.confetti.R
import dev.johnoreilly.confetti.fragment.SessionDetails
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.daysUntil
import java.util.TreeMap

/**
 * A conference's agenda as the widgets step through it: the sessions grouped by start time, one
 * [TimeSlot] per distinct start, in order.
 */
class TimeSlots(val slots: List<TimeSlot>) {

    /**
     * The slot the widgets show by default at [now]: the latest slot that has started and still has
     * a session running, else the first slot still to start, else the last slot. -1 when empty.
     */
    fun currentIndex(now: LocalDateTime): Int {
        if (slots.isEmpty()) return -1
        val running = slots.indexOfLast { it.start <= now && it.end > now }
        if (running >= 0) return running
        val upcoming = slots.indexOfFirst { it.start > now }
        return if (upcoming >= 0) upcoming else slots.lastIndex
    }

    /** The slot [offset] steps from the current one, clamped to the agenda. */
    fun at(now: LocalDateTime, offset: Int): Positioned? {
        val current = currentIndex(now)
        if (current < 0) return null
        val index = (current + offset).coerceIn(0, slots.lastIndex)
        return Positioned(slots[index], index, slots.size, label(slots[index], now))
    }

    /** The slot after the one running at [now]: what "Next" means, for the complication. */
    fun next(now: LocalDateTime): TimeSlot? = slots.firstOrNull { it.start > now }

    data class Positioned(val slot: TimeSlot, val index: Int, val count: Int, val label: SlotLabel) {
        val hasPrevious: Boolean get() = index > 0
        val hasNext: Boolean get() = index < count - 1
    }

    companion object {
        /**
         * Groups [sessions] by start. Sessions longer than [maxSlotHours] (a day-long workshop
         * track, a "venue open" placeholder) would hold their slot open all day, so they only
         * join the slot they start in and don't extend its end.
         */
        fun of(sessions: List<SessionDetails>, maxSlotHours: Int = 3): TimeSlots {
            val byStart = sessions.groupByTo(TreeMap()) { it.startsAt }
            val slots = byStart.map { (start, inSlot) ->
                val short = inSlot.filter { it.durationMinutes() <= maxSlotHours * 60 }
                val end = short.maxOfOrNull { it.endsAt } ?: run {
                    val lastEnd = inSlot.maxOf { it.endsAt }
                    minOf(lastEnd, byStart.higherKey(start) ?: lastEnd)
                }
                TimeSlot(start, end, inSlot.sortedBy { it.room?.name.orEmpty() })
            }
            return TimeSlots(slots)
        }

        private fun SessionDetails.durationMinutes(): Long {
            val days = startsAt.date.daysUntil(endsAt.date).toLong()
            val minutes = (endsAt.hour * 60 + endsAt.minute) - (startsAt.hour * 60 + startsAt.minute)
            return days * 24 * 60 + minutes
        }
    }
}

data class TimeSlot(val start: LocalDateTime, val end: LocalDateTime, val sessions: List<SessionDetails>)

/** How a slot relates to now, as the widget heads it. */
enum class SlotLabel(@StringRes val textRes: Int) {
    Earlier(R.string.slot_earlier),
    Now(R.string.slot_now),
    Next(R.string.slot_next),
    Later(R.string.slot_later),
}

private fun TimeSlots.label(slot: TimeSlot, now: LocalDateTime): SlotLabel = when {
    slot.end <= now -> SlotLabel.Earlier
    slot.start <= now -> SlotLabel.Now
    slot == next(now) -> SlotLabel.Next
    else -> SlotLabel.Later
}

/** Where today sits against a conference's days: before, during (day n of m), or after. */
sealed interface ConferencePhase {
    data class Before(val days: Int) : ConferencePhase
    data class During(val day: Int, val of: Int) : ConferencePhase
    data object After : ConferencePhase

    companion object {
        fun of(days: List<LocalDate>, today: LocalDate): ConferencePhase? {
            if (days.isEmpty()) return null
            val sorted = days.sorted()
            return when {
                today < sorted.first() -> Before(today.daysUntil(sorted.first()))
                today > sorted.last() -> After
                else -> During(sorted.indexOfFirst { it >= today }.coerceAtLeast(0) + 1, sorted.size)
            }
        }
    }
}
