package dev.johnoreilly.confetti.tv

import kotlinx.datetime.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class AgendaTest {

    private fun session(id: String, room: String, start: String, end: String) = TvSession(
        id = id,
        title = "Talk $id",
        startsAt = LocalDateTime.parse(start),
        endsAt = LocalDateTime.parse(end),
        room = room,
        speakers = emptyList(),
    )

    private val sessions = listOf(
        session("a1", "Auditorium", "2026-12-10T09:00", "2026-12-10T10:00"),
        session("a2", "Auditorium", "2026-12-10T10:20", "2026-12-10T11:00"),
        session("b1", "Room A", "2026-12-10T10:20", "2026-12-10T11:00"),
        session("a3", "Auditorium", "2026-12-11T09:00", "2026-12-11T10:00"),
    )
    private val rooms = listOf("Auditorium", "Room A", "Room BC")

    @Test
    fun beforeTheFirstDayShowsTheOpeningSession() {
        val state = agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-09T12:00"))
        assertEquals("a1", assertIs<AgendaState.BeforeConference>(state).firstSession.id)
    }

    @Test
    fun duringATalkShowsNowAndNextPerRoomInBackendOrder() {
        val state = assertIs<AgendaState.Live>(agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-10T09:30")))
        // Room BC has nothing today, so it is left out.
        assertEquals(listOf("Auditorium", "Room A"), state.rooms.map { it.room })
        assertEquals("a1", state.rooms[0].now?.id)
        assertEquals("a2", state.rooms[0].next?.id)
        assertNull(state.rooms[1].now)
        assertEquals("b1", state.rooms[1].next?.id)
    }

    @Test
    fun aSessionEndingNowIsNoLongerCurrent() {
        val state = assertIs<AgendaState.Live>(agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-10T10:00")))
        assertNull(state.rooms.first { it.room == "Auditorium" }.now)
    }

    @Test
    fun roomDisplayCoversOnlyItsRoom() {
        val state = assertIs<AgendaState.Live>(
            agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-10T10:30"), onlyRoom = "Room A"),
        )
        assertEquals("b1", state.rooms.single().now?.id)
    }

    @Test
    fun eveningOfDayOneShowsTomorrowsFirstSession() {
        val state = agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-10T19:00"))
        assertEquals("a3", assertIs<AgendaState.BetweenDays>(state).nextSession.id)
    }

    @Test
    fun afterTheLastSessionTheConferenceHasEnded() {
        assertEquals(AgendaState.Ended, agendaAt(sessions, rooms, LocalDateTime.parse("2026-12-11T12:00")))
    }

    @Test
    fun progressIsTheElapsedFractionOfTheTalk() {
        assertEquals(0.5f, progress(sessions[0], LocalDateTime.parse("2026-12-10T09:30")))
        assertEquals(1f, progress(sessions[0], LocalDateTime.parse("2026-12-10T10:30")))
    }
}
