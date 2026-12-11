package dev.johnoreilly.confetti.wear

/**
 * Requests the watch sends the phone over the Wearable Data Layer (`MessageClient`).
 *
 * The phone owns the conference and the sign-in: the watch asks the phone to change them, and the
 * phone's [dev.johnoreilly.confetti.wear.proto.WearSettings] sync carries the result back to the
 * watch. So a change made on either device applies to both.
 */
object WearRequests {
    /** Payload: [encodeConference]. */
    const val SET_CONFERENCE = "/confetti/request/set_conference"

    /** No payload. */
    const val SIGN_OUT = "/confetti/request/sign_out"

    fun encodeConference(conference: String, themeColor: String?): ByteArray =
        listOfNotNull(conference, themeColor).joinToString("\n").encodeToByteArray()

    /** The conference id and its theme color, or null for a malformed payload. */
    fun decodeConference(data: ByteArray): Pair<String, String?>? {
        val parts = data.decodeToString().split("\n", limit = 2)
        val conference = parts[0].takeIf { it.isNotBlank() } ?: return null
        return conference to parts.getOrNull(1)?.takeIf { it.isNotBlank() }
    }
}
