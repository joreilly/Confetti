package dev.johnoreilly.confetti.share

import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.preview.sessionDetails
import kotlin.test.assertEquals
import kotlin.test.assertTrue

val SessionShareTest by testSuite {
    test("shareUrlIsTheAppDeepLink") {
        assertEquals(
            "https://confetti-app.dev/conference/droidconberlin2026/session/session_999",
            sessionShareUrl("droidconberlin2026", "session_999"),
        )
        assertEquals(
            "https://confetti-app.dev/conference/kc/session/a%2Fb%20%C3%A9",
            sessionShareUrl("kc", "a/b é"),
        )
    }

    test("theMessageHasTitleSpeakersTimeRoomConferenceAndLinkLast") {
        val card = sessionDetails.toSharedCard("kotlinconf2023", "KotlinConf 2023", png = null)

        assertEquals(sessionDetails.title, card.title)
        assertEquals("https://confetti-app.dev/conference/kotlinconf2023/session/368995", card.url)
        val lines = card.message.lines()
        assertEquals(sessionDetails.title, lines[0])
        assertTrue(lines[1].endsWith("Martin Bonnin"), lines[1])
        assertTrue(lines[2].endsWith(", Effectenbeurszaal"), lines[2])
        assertEquals("KotlinConf 2023", lines[3])
        assertEquals("", lines[4])
        assertEquals(card.url, lines.last())
    }

    test("whatIsNotKnownIsLeftOut") {
        val card = sessionDetails.copy(speakers = emptyList(), room = null).toSharedCard("kotlinconf2023", null, png = null)

        assertEquals(listOf(sessionDetails.title, "", card.url), card.message.lines().filterIndexed { i, _ -> i != 1 })
    }
}
