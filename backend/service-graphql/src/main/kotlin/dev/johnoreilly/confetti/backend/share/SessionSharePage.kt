package dev.johnoreilly.confetti.backend.share

import com.apollographql.apollo.api.ExecutionContext
import dev.johnoreilly.confetti.backend.SourceContext
import dev.johnoreilly.confetti.backend.datastore.ConferenceId
import dev.johnoreilly.confetti.backend.graphql.Conference
import dev.johnoreilly.confetti.backend.graphql.DataSource
import dev.johnoreilly.confetti.backend.graphql.DataStoreDataSource
import dev.johnoreilly.confetti.backend.graphql.Session
import dev.johnoreilly.confetti.backend.graphql.TestDataSource
import dev.johnoreilly.confetti.backend.share.PageStyle.Companion.css
import dev.johnoreilly.confetti.livery.ConferenceLook
import dev.johnoreilly.confetti.livery.SessionLinkCard
import dev.johnoreilly.confetti.livery.SessionLinkContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import org.slf4j.LoggerFactory

/**
 * The page behind a shared session link, `https://confetti-app.dev/conference/{conference}/session/{session}`.
 *
 * The Android and iOS apps claim that URL (App Links / Universal Links), so a Confetti user who taps
 * it lands on the session in the app. Everyone else, and every social-network crawler, gets this
 * page: OpenGraph and Twitter Card tags for the link preview, the session itself, and links to the
 * stores.
 */
object SessionSharePage {
  private val logger = LoggerFactory.getLogger(SessionSharePage::class.java)

  const val BASE_URL = "https://confetti-app.dev"
  const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=dev.johnoreilly.confetti"
  const val APP_STORE_URL = "https://apps.apple.com/us/app/confetti/id1660211390"

  fun sessionUrl(conference: String, sessionId: String): String =
    "$BASE_URL/conference/${conference.urlSegment()}/session/${sessionId.urlSegment()}"

  data class Model(
    val url: String,
    val conferenceName: String,
    val title: String,
    val description: String?,
    val speakers: List<String>,
    val room: String?,
    val startsAt: LocalDateTime,
    val endsAt: LocalDateTime,
    val image: PreviewImage?,
    val style: PageStyle,
  )

  /** What a session's picture shows, and the photo to use where it can't be drawn. */
  class LinkImage(val card: SessionLinkCard, val fallback: PreviewImage?)

  /** The version of the picture that would be drawn for a session now, or null when it can't be (`LinkImages.version`). */
  fun interface ImageVersion {
    suspend fun of(conference: String, sessionId: String, card: SessionLinkCard): String?
  }

  /**
   * The picture a link preview draws, with its size in pixels where it is known, so a preview can
   * lay itself out before fetching it. A speaker's photo is whatever size they gave.
   */
  data class PreviewImage(val url: String, val description: String, val width: Int? = null, val height: Int? = null) {
    /** Drawn across the preview; anything else (a speaker's photo) is a thumbnail beside the text. */
    val isWide: Boolean get() = width != null && height != null && width >= height * 3 / 2
  }

  /** Loads the session, or returns null when the conference or the session does not exist. */
  suspend fun load(conference: String, sessionId: String, imageVersion: ImageVersion, look: suspend (conference: String) -> ConferenceLook? = { null }): Model? =
    session(conference, sessionId) { conf, session, context -> model(conference, conf, session, context, imageVersion, look) }

  /** What the picture of a session shows, or null when the conference or the session does not exist. */
  suspend fun linkImage(conference: String, sessionId: String): LinkImage? =
    session(conference, sessionId) { conf, session, context -> linkImage(conference, conf, session, context) }

  private suspend fun <T : Any> session(
    conference: String,
    sessionId: String,
    read: suspend (Conference, Session, ExecutionContext) -> T,
  ): T? = withContext(Dispatchers.IO) {
    if (ConferenceId.entries.none { it.id == conference }) return@withContext null
    val source: DataSource = when (conference) {
      ConferenceId.TestConference.id -> TestDataSource()
      else -> DataStoreDataSource(conference)
    }
    val session = runCatching { source.sessions(listOf(sessionId)).firstOrNull { it.id == sessionId } }.getOrNull()
      ?: return@withContext null
    read(source.conference(), session, SourceContext(source))
  }

  internal suspend fun model(
    conferenceId: String,
    conference: Conference,
    session: Session,
    context: ExecutionContext,
    imageVersion: ImageVersion,
    look: suspend (conference: String) -> ConferenceLook?,
  ): Model {
    val linkImage = linkImage(conferenceId, conference, session, context)
    // Only an extra: whatever goes wrong with it, the page is served.
    val version = try {
      imageVersion.of(conferenceId, session.id, linkImage.card)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      logger.warn("No link image for {}/{}", conferenceId, session.id, e)
      null
    }
    return Model(
      url = sessionUrl(conferenceId, session.id),
      conferenceName = conference.name,
      title = session.title,
      description = session.shortDescription ?: session.description,
      speakers = linkImage.card.speakers,
      room = linkImage.card.room,
      startsAt = session.startsAt,
      endsAt = session.endsAt,
      image = version?.let {
        PreviewImage(
          "$BASE_URL/images/session/${conferenceId.urlSegment()}/${session.id.urlSegment()}?v=$it",
          "${session.title}, ${conference.name}",
          width = (SessionLinkContract.WIDTH_DP * SessionLinkContract.DENSITY).toInt(),
          height = (SessionLinkContract.HEIGHT_DP * SessionLinkContract.DENSITY).toInt(),
        )
      } ?: linkImage.fallback,
      style = PageStyle.of(conferenceId, conference.themeColor, look(conferenceId)),
    )
  }

  private suspend fun linkImage(conferenceId: String, conference: Conference, session: Session, context: ExecutionContext): LinkImage {
    val speakers = session.speakers(context)
    val card = SessionLinkCard(
      conference = conference.name,
      title = session.title,
      time = formatTime(session.startsAt, session.endsAt),
      room = session.rooms(context).joinToString(", ") { it.name }.ifBlank { null },
      speakers = speakers.map { it.name },
      photoUrls = speakers.mapNotNull { it.photoUrl },
    )
    val fallback = speakers.firstOrNull { it.photoUrl != null }
      ?.let { PreviewImage("$BASE_URL/images/avatar/${conferenceId.urlSegment()}/${it.id.urlSegment()}", it.name) }
    return LinkImage(card, fallback)
  }

  fun render(model: Model): String {
    val speakers = model.speakers.joinToString(", ")
    val whenAndWhere = buildList {
      add(formatTime(model.startsAt, model.endsAt))
      model.room?.let { add(it) }
    }.joinToString(" · ")
    val summary = buildString {
      if (speakers.isNotEmpty()) append(speakers).append(" · ")
      append(whenAndWhere)
      append(" · ").append(model.conferenceName)
    }
    val previewDescription = model.description?.let { clip(it, 200) }?.let { "$summary — $it" } ?: summary
    val pageTitle = "${model.title} · ${model.conferenceName}"
    return """
      |<!DOCTYPE html>
      |<html lang="en">
      |<head>
      |<meta charset="utf-8">
      |<meta name="viewport" content="width=device-width, initial-scale=1">
      |<title>${pageTitle.html()}</title>
      |<meta name="description" content="${previewDescription.html()}">
      |<link rel="canonical" href="${model.url.html()}">
      |<meta property="og:type" content="website">
      |<meta property="og:locale" content="en_US">
      |<meta property="og:site_name" content="Confetti">
      |<meta property="og:url" content="${model.url.html()}">
      |<meta property="og:title" content="${pageTitle.html()}">
      |<meta property="og:description" content="${previewDescription.html()}">
      |${model.image?.let { imageTags(it) } ?: ""}
      |<meta name="twitter:card" content="${if (model.image?.isWide == true) "summary_large_image" else "summary"}">
      |<meta name="twitter:title" content="${pageTitle.html()}">
      |<meta name="twitter:description" content="${previewDescription.html()}">
      |<meta name="apple-itunes-app" content="app-id=1660211390, app-argument=${model.url.html()}">
      |<meta name="theme-color" content="${model.style.light.surface.css()}" media="(prefers-color-scheme: light)">
      |<meta name="theme-color" content="${model.style.dark.surface.css()}" media="(prefers-color-scheme: dark)">
      |<style>
      |${model.style.css()}
      |*{box-sizing:border-box}
      |body{font-family:${PageStyle.SYSTEM_FONT};margin:0;min-height:100vh;background:var(--surface);color:var(--on-surface)}
      |body::before{content:"";position:fixed;inset:0 auto 0 0;width:10px;background:linear-gradient(var(--primary),var(--secondary),var(--tertiary))}
      |main{max-width:760px;margin:0 auto;padding:40px 24px 40px 34px}
      |.conf,h1,.meta,.actions{font-family:var(--brand-font)}
      |.conf{color:var(--primary-text);font-weight:700;font-size:1.1rem}
      |h1{font-size:clamp(1.6rem,1.1rem + 2.4vw,2.5rem);line-height:1.25;margin:.5em 0 .7em;overflow-wrap:break-word;text-wrap:balance}
      |.meta{color:var(--muted);margin:.4em 0}
      |.meta strong{color:var(--on-surface)}
      |.desc{font-size:1.05rem;line-height:1.6;white-space:pre-line;overflow-wrap:break-word;margin:1.8em 0}
      |.actions{display:flex;flex-wrap:wrap;gap:12px}
      |.actions a{padding:12px 20px;border:2px solid var(--primary);border-radius:12px;text-decoration:none;font-weight:700}
      |.actions a:focus-visible{outline:3px solid var(--on-surface);outline-offset:3px}
      |.primary{background:var(--primary);color:var(--on-primary)}
      |.secondary{color:var(--primary-text)}
      |footer{color:var(--muted);font-size:.9rem;margin-top:2em}
      |</style>
      |</head>
      |<body>
      |<main>
      |<div class="conf">${model.conferenceName.html()}</div>
      |<h1>${model.title.html()}</h1>
      |${if (speakers.isNotEmpty()) "<p class=\"meta\"><strong>${speakers.html()}</strong></p>" else ""}
      |<p class="meta">${whenAndWhere.html()}</p>
      |${model.description?.let { "<p class=\"desc\">${it.html()}</p>" } ?: ""}
      |<div class="actions">
      |<a class="primary" href="$PLAY_STORE_URL">Get Confetti on Google Play</a>
      |<a class="secondary" href="$APP_STORE_URL">Get Confetti on the App Store</a>
      |</div>
      |<footer>Have Confetti installed? This link opens the session in the app.</footer>
      |</main>
      |</body>
      |</html>
      |""".trimMargin()
  }

  /** X reads OpenGraph's image tags where it has none of its own. */
  private fun imageTags(image: PreviewImage) = listOfNotNull(
    "og:image" to image.url,
    "og:image:type" to "image/png",
    image.width?.let { "og:image:width" to it.toString() },
    image.height?.let { "og:image:height" to it.toString() },
    "og:image:alt" to image.description,
  ).joinToString("\n") { (property, content) -> """<meta property="$property" content="${content.html()}">""" }

  private fun formatTime(start: LocalDateTime, end: LocalDateTime): String {
    val day = start.date
    val month = day.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    val weekday = day.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
    return "$weekday ${day.day} $month, ${start.hhmm()}–${end.hhmm()}"
  }

  private fun LocalDateTime.hhmm() = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

  private fun clip(text: String, max: Int): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= max) flat else flat.take(max - 1).trimEnd() + "…"
  }

  internal fun String.urlSegment(): String =
    java.net.URLEncoder.encode(this, Charsets.UTF_8).replace("+", "%20")

  internal fun String.html(): String = buildString(length) {
    for (c in this@html) {
      when (c) {
        '&' -> append("&amp;")
        '<' -> append("&lt;")
        '>' -> append("&gt;")
        '"' -> append("&quot;")
        '\'' -> append("&#39;")
        else -> append(c)
      }
    }
  }
}
