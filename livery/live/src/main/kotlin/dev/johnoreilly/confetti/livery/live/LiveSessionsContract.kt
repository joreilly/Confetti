package dev.johnoreilly.confetti.livery.live

import ee.schimke.livery.live.LiveContract
import ee.schimke.livery.live.RowField
import ee.schimke.livery.live.fieldsOf
import ee.schimke.livery.protocol.ContractDef
import kotlinx.serialization.Serializable

/** A session as the list shows it: the contract's fields, the data's and the design's. */
@Serializable
data class SessionRow(
    @RowField(maxLength = 64) val id: String,
    @RowField(maxLength = 120) val title: String,
    @RowField(maxLength = 80, description = "already formatted: the time and the room") val where: String? = null,
    @RowField(maxLength = 80) val speakers: String? = null,
    val bookmarked: Boolean = false,
)

/** A conference's sessions with this person's bookmarks: as many rows as there are sessions. */
object LiveSessionsContract : ContractDef("confetti/live-sessions", major = 1, title = "Sessions, live") {
    val title = string("title", required = true, maxLength = 80)
    val note = string("note", maxLength = 80, description = "what went wrong with the last change, if anything")

    val sessions = list("sessions", max = 1_000) { fieldsOf<SessionRow>() }

    val open = action("open", "app:open-session", arg = "id")
    val bookmark = action("bookmark", "app:toggle-bookmark", arg = "id")

    val live = LiveContract(this, sessions to sessions.field("id"))
}
