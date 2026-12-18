package dev.johnoreilly.confetti.backend.share

import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSharePageTest {
  @Test
  fun sessionUrlMatchesTheAppDeepLink() {
    assertEquals(
      "https://confetti-app.dev/conference/droidconberlin2026/session/session_999",
      SessionSharePage.sessionUrl("droidconberlin2026", "session_999"),
    )
    assertEquals(
      "https://confetti-app.dev/conference/test/session/a%2Fb%20c",
      SessionSharePage.sessionUrl("test", "a/b c"),
    )
  }

  @Test
  fun rendersPreviewTagsAndEscapesContent() {
    val html = SessionSharePage.render(
      SessionSharePage.Model(
        url = "https://confetti-app.dev/conference/test/session/s1",
        conferenceName = "Test Conf",
        title = "Compose <3 \"Wear\"",
        description = "A talk & a demo",
        speakers = listOf("Ada", "Grace"),
        room = "Room A",
        startsAt = LocalDateTime(2026, 6, 4, 9, 5),
        endsAt = LocalDateTime(2026, 6, 4, 9, 50),
        imageUrl = "https://confetti-app.dev/images/avatar/test/speaker0",
        themeColor = "#FF0000",
      )
    )

    assertTrue(html.contains("""<meta property="og:title" content="Compose &lt;3 &quot;Wear&quot; · Test Conf">"""))
    assertTrue(html.contains("""<meta property="og:url" content="https://confetti-app.dev/conference/test/session/s1">"""))
    assertTrue(html.contains("""<meta property="og:image" content="https://confetti-app.dev/images/avatar/test/speaker0">"""))
    assertTrue(html.contains("""<meta name="twitter:card" content="summary">"""))
    assertTrue(html.contains("Ada, Grace · Thu 4 Jun, 09:05–09:50 · Room A · Test Conf — A talk &amp; a demo"))
    assertTrue(!html.contains("<3"))
  }

  @Test
  fun loadsATestConferenceSession() = runBlocking {
    val model = SessionSharePage.load("test", "session0")
    assertNotNull(model)
    assertEquals("https://confetti-app.dev/conference/test/session/session0", model!!.url)
    assertTrue(SessionSharePage.render(model).contains("og:description"))
  }

  @Test
  fun unknownConferenceOrSessionIsNotFound() = runBlocking {
    assertNull(SessionSharePage.load("not-a-conference", "session0"))
    assertNull(SessionSharePage.load("test", "no-such-session"))
  }
}
