package dev.johnoreilly.confetti.livery.live

import ee.schimke.livery.live.LiveContract
import ee.schimke.livery.protocol.ContractDef

/** A conference's sessions with this person's bookmarks: as many rows as there are sessions. */
object LiveSessionsContract : ContractDef("confetti/live-sessions", major = 1, title = "Sessions, live") {
    val title = string("title", required = true, maxLength = 80)
    val note = string("note", maxLength = 80, description = "what went wrong with the last change, if anything")

    val sessions = list("sessions", max = 1_000) {
        string("id", required = true, maxLength = 64)
        string("title", required = true, maxLength = 120)
        string("where", maxLength = 80, description = "already formatted: the time and the room")
        string("speakers", maxLength = 80)
        bool("bookmarked", default = false)
    }
    val id = sessions.field("id")
    val sessionTitle = sessions.field("title")
    val where = sessions.field("where")
    val speakers = sessions.field("speakers")
    val bookmarked = sessions.field("bookmarked")

    val open = action("open", "app:open-session", arg = "id")
    val bookmark = action("bookmark", "app:toggle-bookmark", arg = "id")

    val live = LiveContract(this, sessions to id)
}
