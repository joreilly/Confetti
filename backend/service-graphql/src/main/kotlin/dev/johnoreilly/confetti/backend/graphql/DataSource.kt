package dev.johnoreilly.confetti.backend.graphql

import java.util.Base64

interface DataSource {
  fun rooms(): List<Room>
  fun sessions(
    first: Int,
    after: String?,
    filter: SessionFilter?,
    orderBy: SessionOrderBy?
  ): SessionConnection

  fun sessions(ids: List<String>): List<Session>
  fun speakers(first: Int, after: String?): SpeakerConnection
  fun speakers(ids: List<String>): List<Speaker>
  fun venues(): List<Venue>
  fun partnerGroups(): List<PartnerGroup>
  fun conference(): Conference
  fun bookmarks(): Set<String>

  fun addBookmark(sessionId: String): Set<String>
  fun removeBookmark(sessionId: String): Set<String>
  fun speaker(id: String): Speaker
  fun deleteUserData()
}

/** A speaker's place in the lists: by name, and by id among speakers of the same name. */
private data class SpeakerPlace(val name: String, val id: String) : Comparable<SpeakerPlace> {
  override fun compareTo(other: SpeakerPlace) = compareValuesBy(this, other, { it.name }, { it.id })

  fun toCursor(): String = Base64.getUrlEncoder().withoutPadding().encodeToString("$id\n$name".toByteArray())

  companion object {
    fun fromCursor(cursor: String): SpeakerPlace {
      val parts = String(Base64.getUrlDecoder().decode(cursor)).split("\n", limit = 2)
      require(parts.size == 2) { "Not a speakers cursor: $cursor" }
      return SpeakerPlace(name = parts[1], id = parts[0])
    }
  }
}

private val Speaker.place get() = SpeakerPlace(name, id)

/** The order speakers are listed in. */
internal val speakerOrder: Comparator<Speaker> = compareBy { it.place }

/**
 * The [first] speakers after the cursor [after], of a list in [speakerOrder].
 *
 * The cursor is the place of the page's last speaker, or null when nobody follows. It still leads to
 * the next page when that speaker is gone by then.
 */
internal fun List<Speaker>.page(first: Int, after: String?): SpeakerConnection {
  val previous = after?.let(SpeakerPlace::fromCursor)
  val following = if (previous == null) this else filter { it.place > previous }
  val nodes = following.take(first)
  val hasMore = following.size > nodes.size
  return SpeakerConnection(nodes, PageInfo(endCursor = if (hasMore) nodes.lastOrNull()?.place?.toCursor() else null))
}
