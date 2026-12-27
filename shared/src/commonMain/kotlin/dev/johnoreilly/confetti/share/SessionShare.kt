package dev.johnoreilly.confetti.share

import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString
import ee.schimke.livery.share.SharedCard

private const val SHARE_BASE_URL = "https://confetti-app.dev"

/**
 * The link for a session. It is the URL the Android and iOS apps already handle as a deep link,
 * so a Confetti user who opens it lands on the session in the app; anyone else, and social
 * networks building a link preview, get the session page the backend serves at the same address.
 */
fun sessionShareUrl(conference: String, sessionId: String): String =
    "$SHARE_BASE_URL/conference/${conference.encodePathSegment()}/session/${sessionId.encodePathSegment()}"

/** A session as it is shared: its title, speakers, time, room and conference, its link, and [png], its card. */
fun SessionDetails.toSharedCard(conference: String, conferenceName: String?, png: ByteArray?) = SharedCard(
    title = title,
    text = listOfNotNull(
        title,
        speakers.joinToString(", ") { it.sessionSpeakerDetails.name }.ifBlank { null },
        listOfNotNull(detailsTimeString(), room?.name?.ifBlank { null }).joinToString(", "),
        conferenceName,
    ).joinToString("\n"),
    url = sessionShareUrl(conference, id),
    png = png,
    fileName = title,
)

private fun String.encodePathSegment(): String = buildString {
    for (byte in this@encodePathSegment.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val c = code.toChar()
        if (code < 128 && (c.isLetterOrDigit() || c in "-._~")) {
            append(c)
        } else {
            append('%').append(HEX[code shr 4]).append(HEX[code and 0xF])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
