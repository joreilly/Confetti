package dev.johnoreilly.confetti.backend.share

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import dev.johnoreilly.confetti.livery.ConferenceLook
import dev.johnoreilly.confetti.livery.SessionLinkCard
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
        style = PageStyle.of("test", "#FF0000", look = null),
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
    val model = SessionSharePage.load("test", "session0", noImages)!!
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
    val model = SessionSharePage.load("test", "session0", imageVersion = { conference, session, shown ->
      assertEquals("test" to "session0", conference to session)
      card = shown
      "abc"
    })!!
    assertEquals(model.title, card!!.title)
    assertEquals(model.room, card!!.room)
    val html = SessionSharePage.render(model)
    assertTrue(html.contains("""<meta property="og:image" content="https://confetti-app.dev/images/session/test/session0?v=abc">"""))
    assertTrue(html.contains("""<meta property="og:image:width" content="1200">"""))
  }

  test("aPictureThatFailsStillLeavesAPage") {
    val model = SessionSharePage.load("test", "session0", imageVersion = { _, _, _ -> error("down") })!!
    assertEquals(SessionSharePage.load("test", "session0", noImages)!!.image, model.image)
  }

  test("aConferencesColourIsParsed") {
    assertEquals(0x3DDC84, PageStyle.parseColor("0xFF3DDC84"))
    assertEquals(0x3DDC84, PageStyle.parseColor("#3DDC84"))
    assertNull(PageStyle.parseColor("red;}"))
    assertNull(PageStyle.parseColor(""))
  }

  testSuite("aConferencesColourIsReadableInLightAndDark") {
    for (color in listOf("0xFF3DDC84", "0xFFFFBE29", "0xFF0000FF", "0xFFFFFFFF", "0xFF000000", null)) {
      test(color ?: "none") {
        val style = PageStyle.of("test", color, look = null)
        for (c in listOf(style.light, style.dark)) {
          for ((text, on) in listOf(c.primary to c.surface, c.onPrimary to c.primary, c.onSurface to c.surface, c.muted to c.surface)) {
            assertTrue("$color: $c", PageStyle.contrast(text, on) >= 4.5)
          }
        }
      }
    }
  }

  test("aBrandColourTooDimForTextIsLightened") {
    val text = PageStyle.readable(0x7F52FF, ink = 0xFFFFFF, surface = 0x19191C)
    assertTrue(PageStyle.contrast(0x7F52FF, 0x19191C) < 4.5)
    assertTrue(PageStyle.contrast(text, 0x19191C) >= 4.5)
    assertEquals(0x3DDC84, PageStyle.readable(0x3DDC84, ink = 0xF5F7FA, surface = 0x0E1116))
  }

  test("aSeriesLookStylesThePage") {
    val light = ConferenceLook.Colors(0x0B7A43, 0xFFFFFF, 0x4D6300, 0x1A56C4, 0xF4F7F5, 0x0E1116, 0x555F6B)
    val look = ConferenceLook(light, light.copy(surface = 0x000012), listOf(ConferenceLook.Font("abc", 700, italic = false)))
    val html = SessionSharePage.render(SessionSharePage.load("test", "session0", noImages) { look }!!)
    assertTrue(html.contains("--primary:#0b7a43"))
    assertTrue(html.contains("--surface:#000012"))
    assertTrue(html.contains("""src:url("/images/font/test/abc");font-weight:700"""))
  }

  test("unknownConferenceOrSessionIsNotFound") {
    assertNull(SessionSharePage.load("not-a-conference", "session0", noImages))
    assertNull(SessionSharePage.load("test", "no-such-session", noImages))
    assertNull(SessionSharePage.linkImage("test", "no-such-session"))
  }
}
