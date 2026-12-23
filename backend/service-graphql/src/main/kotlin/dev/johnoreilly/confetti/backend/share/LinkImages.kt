package dev.johnoreilly.confetti.backend.share

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * The link preview pictures drawn ahead for each session, in its conference's own Livery design:
 * the link-images workflow (`LinkImages` in `livery/catalog`) publishes them as a branch, with an
 * `index.json` for each conference saying which session has which.
 *
 * Only an extra: with no picture, or no answer in time, a page falls back to the speaker's photo.
 */
class LinkImages(
  private val nanoTime: () -> Long = System::nanoTime,
  private val fetch: (url: String) -> String? = ::get,
) {
  private class Cached(val index: Index?, val at: Long)

  @Serializable
  internal class Index(val width: Int, val height: Int, val images: Map<String, String>)

  private val indexes = ConcurrentHashMap<String, Cached>()

  /** The picture of [sessionId], described as [description]. [conference] must be one that exists. */
  suspend fun find(conference: String, sessionId: String, description: String): SessionSharePage.PreviewImage? {
    val index = index(conference) ?: return null
    val file = index.images[sessionId] ?: return null
    return SessionSharePage.PreviewImage("$BASE_URL/${conference.segment()}/${file.segment()}", description, index.width, index.height)
  }

  private suspend fun index(conference: String): Index? {
    val cached = indexes[conference]
    if (cached != null && nanoTime() - cached.at < KEPT.toNanos()) return cached.index
    // A failure is kept too, so a server that is down isn't asked for every page; the last good index outlives it.
    val index = withContext(Dispatchers.IO) {
      runCatching { fetch("$BASE_URL/${conference.segment()}/index.json")?.let { json.decodeFromString(Index.serializer(), it) } }
        .getOrElse { cached?.index }
    }
    indexes[conference] = Cached(index, nanoTime())
    return index
  }

  private fun String.segment() = URLEncoder.encode(this, Charsets.UTF_8).replace("+", "%20")

  companion object {
    const val BASE_URL = "https://raw.githubusercontent.com/joreilly/Confetti/link-images"
    val KEPT: Duration = Duration.ofMinutes(10)

    private val json = Json { ignoreUnknownKeys = true }
    private val http by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build() }

    /** The text at [url], null where there is none (a conference with no pictures); throws when it can't tell. */
    private fun get(url: String): String? {
      val response = http.send(
        HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(2)).build(),
        HttpResponse.BodyHandlers.ofString(),
      )
      return when (response.statusCode()) {
        200 -> response.body()
        404 -> null
        else -> error("$url: ${response.statusCode()}")
      }
    }
  }
}
