package dev.johnoreilly.confetti.backend.graphql

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PagingTest {
  private val source = TestDataSource()

  @Test
  fun followingTheSpeakersCursorReturnsEverySpeakerOnce() {
    val all = source.speakers(first = 1000, after = null).nodes.map { it.id }

    assertEquals(all, allPages { source.speakers(first = 30, after = it).let { page -> page.nodes.map { it.id } to page.pageInfo } })
  }

  @Test
  fun theLastSpeakersPageHasNoCursor() {
    val count = source.speakers(first = 1000, after = null).nodes.size

    assertNull(source.speakers(first = count, after = null).pageInfo.endCursor)
    assertNull(source.speakers(first = count + 1, after = null).pageInfo.endCursor)
  }

  @Test
  fun aSpeakerRemovedBetweenPagesDoesNotEndTheList() {
    val speakers = source.speakers(first = 1000, after = null).nodes
    val firstPage = speakers.page(first = 30, after = null)

    val nextPage = (speakers - firstPage.nodes.last()).page(first = 1000, after = firstPage.pageInfo.endCursor)

    assertEquals(speakers.drop(30).map { it.id }, nextPage.nodes.map { it.id })
  }

  @Test
  fun speakersOfTheSameNameAreAllListed() {
    val speakers = source.speakers(first = 9, after = null).nodes.map { it.copy(name = "Same Name") }.sortedWith(speakerOrder)

    assertEquals(
      speakers.map { it.id },
      allPages { speakers.page(first = 2, after = it).let { page -> page.nodes.map { it.id } to page.pageInfo } },
    )
  }

  @Test
  fun aCursorTheBackendDidNotMakeIsAnError() {
    assertThrows(IllegalArgumentException::class.java) { source.speakers(first = 30, after = "speaker29") }
  }

  @Test
  fun theTestConferencesSessionsAreLimitedWhateverIsAskedFor() {
    assertEquals(1000, source.sessions(first = 2_000, after = "-1000", filter = null, orderBy = null).nodes.size)
    assertEquals(500, source.sessions(first = Int.MAX_VALUE, after = "500", filter = null, orderBy = null).nodes.size)
  }

  @Test
  fun theTestConferencesSessionsEnd() {
    val all = source.sessions(first = 5000, after = null, filter = null, orderBy = null)

    assertNull(all.pageInfo.endCursor)
    assertEquals(
      all.nodes.map { it.id },
      allPages { source.sessions(first = 300, after = it, filter = null, orderBy = null).let { page -> page.nodes.map { it.id } to page.pageInfo } },
    )
  }

  private fun allPages(page: (after: String?) -> Pair<List<String>, PageInfo>): List<String> = buildList {
    var after: String? = null
    repeat(100) {
      val (ids, pageInfo) = page(after)
      addAll(ids)
      after = pageInfo.endCursor ?: return@buildList
    }
    error("The cursors never end")
  }
}
