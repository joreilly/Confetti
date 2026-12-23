package dev.johnoreilly.confetti.backend.share

import dev.johnoreilly.confetti.livery.LinkImages
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.server.ServerResponse
import org.springframework.web.reactive.function.server.bodyValueAndAwait
import org.springframework.web.reactive.function.server.buildAndAwait
import java.net.URI

private val logger = LoggerFactory.getLogger(LinkImages::class.java)

/**
 * The picture of a session's link, as its page ([SessionSharePage]) names it: drawn now, and kept by
 * the CDN for as long as [version] is what it would draw. A page from before a change names an
 * older version: it gets the session as it is now, only not for good.
 *
 * Where it can't be drawn, the speaker's photo, as the page has with no picture at all.
 */
suspend fun LinkImages.sessionLinkImage(conference: String, sessionId: String, version: String?): ServerResponse {
  val link = SessionSharePage.linkImage(conference, sessionId) ?: return ServerResponse.notFound().buildAndAwait()
  val picture = try {
    draw(conference, sessionId, link.card)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Throwable) {
    // Throwable: a missing native library is an Error, and no reason to have no preview.
    logger.error("Can't draw the link image of {}/{}", conference, sessionId, e)
    null
  }
  if (picture == null) {
    val photo = link.fallback ?: return ServerResponse.notFound().buildAndAwait()
    return ServerResponse.temporaryRedirect(URI(photo.url)).header("Cache-Control", BRIEFLY).buildAndAwait()
  }
  return ServerResponse.ok()
    .contentType(MediaType.IMAGE_PNG)
    .header("Cache-Control", if (picture.complete && version == picture.version) FOR_GOOD else BRIEFLY)
    .bodyValueAndAwait(picture.png)
}

private const val FOR_GOOD = "public, max-age=31536000, immutable"
private const val BRIEFLY = "public, max-age=300"
