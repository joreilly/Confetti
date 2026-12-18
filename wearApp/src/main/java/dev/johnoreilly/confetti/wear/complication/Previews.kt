package dev.johnoreilly.confetti.wear.complication

import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.wear.preview.TestFixtures
import dev.johnoreilly.confetti.wear.widget.ConferenceSnapshot
import dev.johnoreilly.confetti.wear.widget.TimeSlots
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone

/**
 * A plausible conference morning for the widget and complication previews (and the picker's
 * preview data): three slots, two rooms each, one session bookmarked, at 10:20 on day one.
 */
object Previews {
    private val john = TestFixtures.JohnOreilly
    private val martin = TestFixtures.MartinBonnin

    private fun session(
        id: String,
        title: String,
        room: String,
        start: String,
        end: String,
        vararg speakers: SessionDetails.Speaker,
    ) = TestFixtures.sessionDetails.copy(
        id = id,
        title = title,
        startsAt = LocalDateTime.parse(start),
        endsAt = LocalDateTime.parse(end),
        room = SessionDetails.Room(name = room, id = room, __typename = "Room"),
        speakers = speakers.toList(),
    )

    val sessions = listOf(
        session("k1", "Keynote", "Main Hall", "2026-05-21T09:00", "2026-05-21T10:00", john, martin),
        session("a1", "Glance Wear Widgets in Practice", "Room A", "2026-05-21T10:15", "2026-05-21T11:00", john),
        session("b1", "Coroutines Beyond the Basics", "Room B", "2026-05-21T10:15", "2026-05-21T11:00", martin),
        session("c1", "Remote Compose Deep Dive", "Room C", "2026-05-21T10:15", "2026-05-21T11:00"),
        session("a2", "Compose on Every Surface", "Room A", "2026-05-21T11:15", "2026-05-21T12:00", martin),
        session("b2", "KMP at Scale", "Room B", "2026-05-21T11:15", "2026-05-21T12:00", john),
    )

    fun snapshot(now: String = "2026-05-21T10:20") = ConferenceSnapshot(
        id = "kotlinconf2026",
        name = "KotlinConf",
        days = listOf(LocalDate.parse("2026-05-21"), LocalDate.parse("2026-05-22")),
        themeColor = "0xFF7F52FF",
        timeZone = TimeZone.of("Europe/Berlin"),
        now = LocalDateTime.parse(now),
        slots = TimeSlots.of(sessions),
        venue = ConferenceSnapshot.Venue("Messe München", "Messegelände, 81823 München", 48.1351, 11.6969),
        bookmarks = setOf("a1"),
    )

    val snapshot = snapshot()
}
