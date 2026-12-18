package dev.johnoreilly.confetti.share

import dev.johnoreilly.confetti.preview.sessionDetails
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SessionShareTest {
    @Test
    fun shareUrlIsTheAppDeepLink() {
        assertEquals(
            "https://confetti-app.dev/conference/droidconberlin2026/session/session_999",
            sessionShareUrl("droidconberlin2026", "session_999"),
        )
        assertEquals(
            "https://confetti-app.dev/conference/kc/session/a%2Fb%20%C3%A9",
            sessionShareUrl("kc", "a/b é"),
        )
    }

    @Test
    fun shareTextHasTitleSpeakersTimeRoomAndLinkLast() {
        val content = sessionDetails.shareContent("kotlinconf2023")

        assertEquals(sessionDetails.title, content.title)
        assertEquals("https://confetti-app.dev/conference/kotlinconf2023/session/368995", content.url)
        val lines = content.text.lines()
        assertEquals(sessionDetails.title, lines[0])
        assertTrue(lines[1].endsWith("Martin Bonnin"), lines[1])
        assertTrue(lines[2].endsWith(", Effectenbeurszaal"), lines[2])
        assertEquals("", lines[3])
        assertEquals(content.url, lines.last())
    }
}
