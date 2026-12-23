package dev.johnoreilly.confetti.backend.share

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkImagesTest {
  private var now = 0L
  private val asked = mutableListOf<String>()
  private var answer: () -> String? = { """{"width":1200,"height":630,"images":{"1":"abc.png"}}""" }
  private val images = LinkImages({ now }) { url -> asked += url; answer() }

  private fun find(session: String = "1", conference: String = "kotlinconf2026") =
    runBlocking { images.find(conference, session, "A talk, KotlinConf 2026") }

  @Test
  fun aDrawnSessionHasItsOwnPicture() {
    assertEquals(
      SessionSharePage.PreviewImage("${LinkImages.BASE_URL}/kotlinconf2026/abc.png", "A talk, KotlinConf 2026", 1200, 630),
      find(),
    )
    assertEquals(listOf("${LinkImages.BASE_URL}/kotlinconf2026/index.json"), asked)
    assertNull(find("not drawn yet"))
  }

  @Test
  fun theIndexIsKeptForAWhile() {
    find()
    now += LinkImages.KEPT.toNanos() - 1
    find()
    assertEquals(1, asked.size)
    now += 1
    find()
    assertEquals(2, asked.size)
  }

  @Test
  fun aConferenceWithNoPicturesHasNoneAndIsNotAskedForEachTime() {
    answer = { null }
    assertNull(find())
    assertNull(find())
    assertEquals(1, asked.size)
  }

  @Test
  fun aFailureKeepsTheLastGoodIndex() {
    find()
    now += LinkImages.KEPT.toNanos()
    answer = { error("down") }
    assertEquals("${LinkImages.BASE_URL}/kotlinconf2026/abc.png", find()?.url)
    assertNull(find(conference = "devfestlyon2026"))
  }

  @Test
  fun aTestSessionsPageShowsItsPicture() = runBlocking {
    answer = { """{"width":1200,"height":630,"images":{"session0":"abc.png"}}""" }
    val html = SessionSharePage.render(SessionSharePage.load("test", "session0", images)!!)
    assertTrue(html.contains("""<meta property="og:image" content="${LinkImages.BASE_URL}/test/abc.png">"""))
    assertTrue(html.contains("""content="summary_large_image""""))
  }
}
