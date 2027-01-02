package dev.johnoreilly.confetti.backend.graphql

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.assertEquals
import kotlin.test.assertNull

val PlacementCardTest by testSuite {
  val source = TestDataSource()

  test("theTestConferenceHasANoticeOnTheHomeScreen") {
    val card = source.placementCard("home.feed", sessionId = null)!!

    assertEquals("confetti.notice", card.kind)
    assertEquals(setOf("label", "title", "text", "link"), Json.parseToJsonElement(card.value).jsonObject.keys)
  }

  test("onlyOneTalkHasACard") {
    assertEquals("test-session0-slides", source.placementCard("session.footer", "session0")?.id)
    assertNull(source.placementCard("session.footer", "session1"))
    assertNull(source.placementCard("session.footer", sessionId = null))
  }

  test("aPlaceTheServerDoesNotKnowHasNothing") {
    assertNull(source.placementCard("speaker.footer", sessionId = null))
  }
}
