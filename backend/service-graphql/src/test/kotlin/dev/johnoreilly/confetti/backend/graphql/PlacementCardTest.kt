package dev.johnoreilly.confetti.backend.graphql

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacementCardTest {
  private val source = TestDataSource()

  @Test
  fun theTestConferenceHasANoticeOnTheHomeScreen() {
    val card = source.placementCard("home.feed", sessionId = null)!!

    assertEquals("confetti.notice", card.kind)
    assertEquals(setOf("label", "title", "text", "link"), Json.parseToJsonElement(card.value).jsonObject.keys)
  }

  @Test
  fun onlyOneTalkHasACard() {
    assertEquals("test-session0-slides", source.placementCard("session.footer", "session0")?.id)
    assertNull(source.placementCard("session.footer", "session1"))
    assertNull(source.placementCard("session.footer", sessionId = null))
  }

  @Test
  fun aPlaceTheServerDoesNotKnowHasNothing() {
    assertNull(source.placementCard("speaker.footer", sessionId = null))
  }
}
