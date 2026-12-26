package dev.johnoreilly.confetti.backend.share

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.livery.SessionLinkCard
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

val SessionSharePageTest by testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
  val noImages = SessionSharePage.ImageVersion { _, _, _ -> null }

  test("sessionUrlMatchesTheAppDeepLink") {
    assertEquals(
      "https://confetti-app.dev/conference/droidconberlin2026/session/session_999",
      SessionSharePage.sessionUrl("droidconberlin2026", "session_999"),
    )
    assertEquals(
      "https://confetti-app.dev/conference/test/session/a%2Fb%20c",
      SessionSharePage.sessionUrl("test", "a/b c"),
    )
  }

  test("rendersPreviewTagsAndEscapesContent") {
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
        image = SessionSharePage.PreviewImage("https://confetti-app.dev/images/avatar/test/speaker0", "Ada"),
        themeColor = "#FF0000",
      )
    )

    assertTrue(html.contains("""<meta property="og:title" content="Compose &lt;3 &quot;Wear&quot; · Test Conf">"""))
    assertTrue(html.contains("""<meta property="og:url" content="https://confetti-app.dev/conference/test/session/s1">"""))
    assertTrue(html.contains("""<meta property="og:image" content="https://confetti-app.dev/images/avatar/test/speaker0">"""))
    assertTrue(!html.contains("og:image:width"))
    assertTrue(html.contains("""<meta property="og:image:alt" content="Ada">"""))
    assertTrue(html.contains("""<meta name="twitter:card" content="summary">"""))
    assertTrue(html.contains("Ada, Grace · Thu 4 Jun, 09:05–09:50 · Room A · Test Conf — A talk &amp; a demo"))
    assertTrue(!html.contains("<3"))
  }

  test("aWideImageIsDrawnAcrossThePreview") {
    val model = runBlocking { SessionSharePage.load("test", "session0", noImages) }!!
    val html = SessionSharePage.render(
      model.copy(image = SessionSharePage.PreviewImage("https://confetti-app.dev/card.png", "The session's card", 1200, 630))
    )
    assertTrue(html.contains("""<meta property="og:image:width" content="1200">"""))
    assertTrue(html.contains("""<meta property="og:image:height" content="630">"""))
    assertTrue(html.contains("""<meta name="twitter:card" content="summary_large_image">"""))
  }

  test("loadsATestConferenceSession") {
    val model = SessionSharePage.load("test", "session0", noImages)
    assertNotNull(model)
    assertEquals("https://confetti-app.dev/conference/test/session/session0", model!!.url)
    assertTrue(SessionSharePage.render(model).contains("og:description"))
  }

  test("aSessionsPageNamesItsOwnPicture") {
    var card: SessionLinkCard? = null
    val model = SessionSharePage.load("test", "session0") { conference, session, shown ->
      assertEquals("test" to "session0", conference to session)
      card = shown
      "abc"
    }!!
    assertEquals(model.title, card!!.title)
    assertEquals(model.room, card!!.room)
    val html = SessionSharePage.render(model)
    assertTrue(html.contains("""<meta property="og:image" content="https://confetti-app.dev/images/session/test/session0?v=abc">"""))
    assertTrue(html.contains("""<meta property="og:image:width" content="1200">"""))
  }

  test("aPictureThatFailsStillLeavesAPage") {
    val model = SessionSharePage.load("test", "session0") { _, _, _ -> error("down") }!!
    assertEquals(SessionSharePage.load("test", "session0", noImages)!!.image, model.image)
  }

  test("unknownConferenceOrSessionIsNotFound") {
    assertNull(SessionSharePage.load("not-a-conference", "session0", noImages))
    assertNull(SessionSharePage.load("test", "no-such-session", noImages))
    assertNull(SessionSharePage.linkImage("test", "no-such-session"))
  }
}
