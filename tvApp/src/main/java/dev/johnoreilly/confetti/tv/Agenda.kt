package dev.johnoreilly.confetti.tv

import kotlinx.datetime.LocalDateTime

/** A session as the TV displays show it. Times are the conference's local wall-clock time. */
data class TvSession(
    val id: String,
    val title: String,
    val startsAt: LocalDateTime,
    val endsAt: LocalDateTime,
    val room: String?,
    val speakers: List<TvSpeaker>,
)

data class TvSpeaker(val name: String, val photoUrl: String?)

/** What one room shows: the session running now, if any, and the next one today. */
data class RoomStatus(val room: String, val now: TvSession?, val next: TvSession?)

/** Everything a display needs, computed for one instant. */
sealed interface AgendaState {
    /** The conference hasn't started yet. */
    data class BeforeConference(val firstSession: TvSession) : AgendaState

    /** Today is a conference day. [rooms] holds only rooms with something still to come. */
    data class Live(val rooms: List<RoomStatus>) : AgendaState

    /** A gap between conference days: nothing left today, more on a later day. */
    data class BetweenDays(val nextSession: TvSession) : AgendaState

    /** The last session has ended. */
    data object Ended : AgendaState
}

/**
 * Works out what each room is showing at [now].
 *
 * [roomOrder] is the backend's room order, so the displays list rooms the way the conference does.
 * When [onlyRoom] is set, the result covers just that room.
 */
fun agendaAt(
    sessions: List<TvSession>,
    roomOrder: List<String>,
    now: LocalDateTime,
    onlyRoom: String? = null,
): AgendaState {
    val relevant = sessions
        .filter { it.room != null && (onlyRoom == null || it.room == onlyRoom) }
        .sortedBy { it.startsAt }
    if (relevant.isEmpty()) return AgendaState.Ended

    if (now < relevant.first().startsAt && now.date < relevant.first().startsAt.date) {
        return AgendaState.BeforeConference(relevant.first())
    }

    val today = relevant.filter { it.startsAt.date == now.date }
    val rooms = (roomOrder + today.mapNotNull { it.room })
        .distinct()
        .filter { onlyRoom == null || it == onlyRoom }
        .mapNotNull { room ->
            val inRoom = today.filter { it.room == room }
            val current = inRoom.lastOrNull { it.startsAt <= now && now < it.endsAt }
            val next = inRoom.firstOrNull { it.startsAt > now }
            if (current == null && next == null) null else RoomStatus(room, current, next)
        }
    if (rooms.isNotEmpty()) return AgendaState.Live(rooms)

    val later = relevant.firstOrNull { it.startsAt > now }
    return if (later != null) AgendaState.BetweenDays(later) else AgendaState.Ended
}

/** Remaining sessions today in [room], after the "next" one (for the room display's list). */
fun laterToday(sessions: List<TvSession>, room: String, now: LocalDateTime, skip: Set<String>): List<TvSession> =
    sessions
        .filter { it.room == room && it.startsAt.date == now.date && it.startsAt > now && it.id !in skip }
        .sortedBy { it.startsAt }

/** Fraction of [session] that has elapsed at [now], clamped to 0..1. */
fun progress(session: TvSession, now: LocalDateTime): Float {
    val start = session.startsAt.minutesOfDay()
    val end = session.endsAt.minutesOfDay()
    if (end <= start) return 0f
    return ((now.minutesOfDay() - start).toFloat() / (end - start)).coerceIn(0f, 1f)
}

/** Whole minutes from [now] until [time], on the same day. */
fun minutesUntil(time: LocalDateTime, now: LocalDateTime): Int =
    if (time.date != now.date) Int.MAX_VALUE else time.minutesOfDay() - now.minutesOfDay()

private fun LocalDateTime.minutesOfDay() = hour * 60 + minute
