package dev.johnoreilly.confetti.share

import androidx.compose.runtime.Composable
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.ui.sessions.detailsTimeString

/** What a share action hands to the platform: a subject line, the message body and the link in it. */
data class ShareContent(
    val title: String,
    val text: String,
    val url: String,
)

private const val SHARE_BASE_URL = "https://confetti-app.dev"

/**
 * The link for a session. It is the URL the Android and iOS apps already handle as a deep link,
 * so a Confetti user who opens it lands on the session in the app; anyone else, and social
 * networks building a link preview, get the session page the backend serves at the same address.
 */
fun sessionShareUrl(conference: String, sessionId: String): String =
    "$SHARE_BASE_URL/conference/${conference.encodePathSegment()}/session/${sessionId.encodePathSegment()}"

/**
 * The share message for a session: its title, speakers, time and room, then the link. The link
 * comes last on its own line so messengers and social networks pick it up for their preview.
 */
fun SessionDetails.shareContent(conference: String): ShareContent {
    val url = sessionShareUrl(conference, id)
    val text = buildString {
        appendLine(title)
        val speakerNames = speakers.joinToString(", ") { it.sessionSpeakerDetails.name }
        if (speakerNames.isNotBlank()) appendLine(speakerNames)
        append(detailsTimeString())
        room?.name?.takeIf { it.isNotBlank() }?.let { append(", ").append(it) }
        appendLine()
        appendLine()
        append(url)
    }
    return ShareContent(title = title, text = text, url = url)
}

/**
 * Returns the platform's share action: the system share sheet on Android and iOS, the Web Share
 * API (or the clipboard) in the browser, and the clipboard on desktop.
 */
@Composable
expect fun rememberShareAction(): (ShareContent) -> Unit

private fun String.encodePathSegment(): String = buildString {
    for (byte in this@encodePathSegment.encodeToByteArray()) {
        val c = byte.toInt().toChar()
        if (c.isLetterOrDigit() && c.code < 128 || c in "-._~") {
            append(c)
        } else {
            append('%')
            append(HEX[(byte.toInt() shr 4) and 0xF])
            append(HEX[byte.toInt() and 0xF])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
