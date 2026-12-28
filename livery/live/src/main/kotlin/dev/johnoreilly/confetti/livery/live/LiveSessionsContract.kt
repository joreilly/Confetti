package dev.johnoreilly.confetti.livery.live

import ee.schimke.livery.live.LiveContractDef
import kotlinx.serialization.Serializable

/** What the list shows: the contract's inputs, the data and what the design reads. */
@Serializable
data class SessionList(val title: String, val note: String? = null, val sessions: List<SessionRow> = emptyList())

@Serializable
data class SessionRow(
    val id: String,
    val title: String,
    val where: String? = null,
    val speakers: String? = null,
    val bookmarked: Boolean = false,
)

/** A conference's sessions with this person's bookmarks: as many rows as there are sessions. */
object LiveSessionsContract : LiveContractDef<SessionList>(SessionList.serializer(), "confetti/live-sessions", major = 1, title = "Sessions, live") {
    val title = string(SessionList::title, maxLength = 80)
    val note = string(SessionList::note, maxLength = 80, description = "what went wrong with the last change, if anything")

    val sessions = list(SessionList::sessions, key = SessionRow::id, max = 1_000) {
        string(SessionRow::id, maxLength = 64)
        string(SessionRow::title, maxLength = 120)
        string(SessionRow::where, maxLength = 80, description = "already formatted: the time and the room")
        string(SessionRow::speakers, maxLength = 80)
        bool(SessionRow::bookmarked)
    }

    val open = action("open", "app:open-session", arg = SessionRow::id)
    val bookmark = action("bookmark", "app:toggle-bookmark", arg = SessionRow::id)
}
