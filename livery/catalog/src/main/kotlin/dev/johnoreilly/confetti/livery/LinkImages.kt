package dev.johnoreilly.confetti.livery

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import ee.schimke.composeai.rcplayer.compose.RcImageLoader
import ee.schimke.composeai.rcplayer.protocol.RcBitmapData
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.client.TemplateSelector
import ee.schimke.livery.protocol.Manifest
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.TemplateEntry
import ee.schimke.livery.render.RenderSpec
import ee.schimke.livery.render.TemplateRenderer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString
import org.jetbrains.skia.Image
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Draws the link preview picture (`og:image`) of every session people may still share, with the
 * conference's own Livery design. Run by .github/workflows/link-images.yml, which publishes the
 * output as the `link-images` branch; the backend's session page (SessionSharePage) links to it:
 *
 *   <conference>/index.json          { "width": 1200, "height": 630, "images": { "<session id>": "<hash>.png" } }
 *   <conference>/<hash>.png
 *
 * A picture is named by what is in it, so one that hasn't changed isn't drawn again, and one that
 * has gets a new address, which is what makes a site fetch it again.
 */

/** A conference, as the pictures need it. */
class LinkConference(val id: String, val name: String, val days: List<LocalDate>)

/** A session's id and what its picture shows. */
class LinkSession(val id: String, val card: SessionLinkCard)

/** Where the conferences come from: Confetti's own API, or a test's. */
interface LinkSource {
    fun conferences(): List<LinkConference>
    fun sessions(conference: LinkConference): List<LinkSession>

    /** An image's bytes, or null where it can't be had. */
    fun photo(url: String): ByteArray?
}

/** Draws with the channels `buildLiveryChannels` built ([channels]), as an app plays them. */
class LinkImages(private val channels: File, private val source: LinkSource) {
    private val json = Json { ignoreUnknownKeys = true }
    private val manifests = mutableMapOf<String, Manifest>()
    private val photos = mutableMapOf<String, ImageBitmap?>()

    /**
     * Brings [out] up to date: the conferences that end no earlier than [KEPT_DAYS] before [today]
     * are drawn, and any other is removed. Returns how many pictures were drawn.
     */
    fun update(out: File, today: LocalDate, only: String? = null): Int {
        val current = source.conferences().filter { c -> c.days.maxOrNull()?.let { it >= today.minusDays(KEPT_DAYS) } == true }
        // A server that lists nothing is more likely broken than out of conferences.
        check(current.isNotEmpty()) { "no current conference: nothing changed" }
        out.listFiles { f -> f.resolve(INDEX).isFile }.orEmpty().filter { dir -> current.none { it.id == dir.name } }.forEach { it.deleteRecursively() }
        return current.filter { only == null || it.id == only }.sumOf { update(it, out.resolve(it.id)) }
    }

    private fun update(conference: LinkConference, dir: File): Int {
        val sessions = source.sessions(conference)
        if (sessions.isEmpty()) return 0
        dir.mkdirs()
        val before = dir.resolve(INDEX).takeIf { it.isFile }
            ?.let { json.parseToJsonElement(it.readText()).jsonObject.getValue("images").jsonObject.values.map { v -> v.jsonPrimitive.content } }
            .orEmpty().toSet()
        var drawn = 0
        val images = sessions.associate { session ->
            val template = select(conference.id, session.id)
            // Drawn already with every photo, or else with those that load now: one that failed is tried again next time.
            var card = session.card
            var file = fileName(template, card)
            if (!dir.resolve(file).isFile) {
                card = card.copy(photoUrls = card.photoUrls.filter { photo(it) != null })
                file = fileName(template, card)
            }
            if (!dir.resolve(file).isFile) {
                dir.resolve(file).writeBytes(draw(seriesOf(conference.id), template, card))
                drawn++
            }
            session.id to file
        }
        dir.resolve(INDEX).writeText(buildJsonObject {
            put("width", SPEC.widthPx); put("height", SPEC.heightPx)
            putJsonObject("images") { images.toSortedMap().forEach { (id, file) -> put(id, file) } }
        }.toString() + "\n")
        // The last run's pictures stay for one more: a page served a moment ago still names them.
        val kept = images.values.toSet() + before
        dir.listFiles { f -> f.extension == "png" && f.name !in kept }.orEmpty().forEach { it.delete() }
        println("${conference.id}: ${images.size} sessions, $drawn drawn")
        return drawn
    }

    /** The design an app would pick: one made for this session first, then its conference's, then everyone's. */
    internal fun select(conference: String, session: String): TemplateEntry {
        val series = seriesOf(conference)
        val manifest = manifests.getOrPut(series) {
            json.decodeFromString(Manifest.serializer(), channels.resolve("$series/manifest.json").readText())
        }
        val queries = listOf(mapOf("session" to session), emptyMap()).map { specific ->
            TemplateQuery(
                SessionLinkContract.ref, CAPS, widthDp = LINK_IMAGE_WIDTH_DP, heightDp = LINK_IMAGE_HEIGHT_DP,
                tags = mapOf(ConferenceSeries.TAG to series) + specific, facts = ConferenceSeries.facts(conference),
            )
        }
        return TemplateSelector.selectFirst(manifest, queries)?.value
            ?: error("no ${SessionLinkContract.ref} design for $conference in $series")
    }

    private fun seriesOf(conference: String) =
        ConferenceSeries.catalogFor(conference, ConferenceSeries.ALL.filter { channels.resolve("$it/manifest.json").isFile }.toSet())

    private fun fileName(template: TemplateEntry, card: SessionLinkCard): String =
        "$RENDERER ${template.sha256} ${card.toJson()}".encodeUtf8().sha256().hex().take(20) + ".png"

    private fun draw(series: String, template: TemplateEntry, card: SessionLinkCard): ByteArray {
        val urls = card.photoUrls.filter { it.startsWith("https://") }
        return TemplateRenderer.png(
            template = blob(series, template.sha256).toByteString(),
            bindings = bind(SessionLinkContract, card.toJson()),
            spec = SPEC,
            images = Photos(urls.map(::photo)),
            typefaces = CatalogFonts.forSeries(series),
        ).toByteArray()
    }

    private fun blob(series: String, sha: String): ByteArray =
        channels.resolve("$series/blobs").walk().first { it.isFile && it.name.startsWith(sha) }.readBytes()

    private fun photo(url: String): ImageBitmap? = photos.getOrPut(url) {
        source.photo(url)?.let { bytes -> runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull() }
    }

    /** The document's `photo<n>`, from those already fetched, so they are in the first frame. */
    private class Photos(private val images: List<ImageBitmap?>) : RcImageLoader {
        override fun cached(bitmap: RcBitmapData): ImageBitmap? =
            bitmap.data.decodeToString().substringAfterLast("photo", "").toIntOrNull()?.let(images::getOrNull)

        override suspend fun load(bitmap: RcBitmapData): ImageBitmap? = cached(bitmap)
    }

    companion object {
        const val INDEX = "index.json"

        /** After this long past its end, a conference's links show the speaker's photo instead. */
        const val KEPT_DAYS = 60L

        /** Part of every file's name: change it when the same template and data would draw differently. */
        private const val RENDERER = "1"
        private val SPEC = RenderSpec(LINK_IMAGE_WIDTH_DP, LINK_IMAGE_HEIGHT_DP, LINK_IMAGE_DENSITY)
        private val CAPS = PlayerCapabilities("snapshot", maxRcApiLevel = 7, profiles = setOf("androidx"), themes = setOf("baked:light"))
    }
}

/** Confetti's public GraphQL API at [server] (`https://confetti-app.dev`). */
class ConfettiApi(private val server: String) : LinkSource {
    private val http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(TIMEOUT).build()

    override fun conferences(): List<LinkConference> =
        query("{ conferences { id name days } }").getValue("conferences").jsonArray.map { it.jsonObject }.map { c ->
            LinkConference(c.text("id")!!, c.text("name")!!, c.getValue("days").jsonArray.map { LocalDate.parse(it.jsonPrimitive.content) })
        }

    override fun sessions(conference: LinkConference): List<LinkSession> = buildList {
        var after: String? = null
        do {
            val page = query(sessionsAfter(after), conference.id).getValue("sessions").jsonObject
            val nodes = page.getValue("nodes").jsonArray
            nodes.mapTo(this) { session(conference, it.jsonObject) }
            // Past the last page there may still be a cursor, to an empty one.
            after = if (nodes.isEmpty()) null else page.getValue("pageInfo").jsonObject.text("endCursor")
        } while (after != null)
    }

    override fun photo(url: String): ByteArray? = runCatching {
        val response = http.send(HttpRequest.newBuilder(URI(url)).timeout(TIMEOUT).build(), HttpResponse.BodyHandlers.ofByteArray())
        response.body().takeIf { response.statusCode() == 200 }
    }.getOrNull()

    private fun session(conference: LinkConference, s: JsonObject): LinkSession {
        val speakers = s.getValue("speakers").jsonArray.map { it.jsonObject }
        return LinkSession(
            s.text("id")!!,
            SessionLinkCard(
                conference = conference.name,
                title = s.text("title")!!,
                time = linkTime(LocalDateTime.parse(s.text("startsAt")!!), LocalDateTime.parse(s.text("endsAt")!!)),
                room = s.getValue("rooms").jsonArray.joinToString(", ") { it.jsonObject.text("name").orEmpty() },
                speakers = speakers.map { it.text("name")!! },
                photoUrls = speakers.mapNotNull { it.text("photoUrl") },
            ),
        )
    }

    private fun query(document: String, conference: String? = null): JsonObject {
        val body = buildJsonObject { put("query", document) }.toString()
        val request = HttpRequest.newBuilder(URI("$server/graphql")).timeout(TIMEOUT)
            .header("Content-Type", "application/json")
            .apply { conference?.let { header("conference", it) } }
            .POST(HttpRequest.BodyPublishers.ofString(body)).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "$server/graphql: ${response.statusCode()}" }
        val result = Json.parseToJsonElement(response.body()).jsonObject
        check(result["errors"].let { it == null || it is JsonNull }) { "$server/graphql: ${result["errors"]}" }
        return result.getValue("data").jsonObject
    }

    private fun JsonObject.text(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(30)

        /** The first page has no `after` at all: the server refuses a variable for it that is null. */
        fun sessionsAfter(cursor: String?): String = """{
            sessions(first: 100${cursor?.let { ", after: ${JsonPrimitive(it)}" }.orEmpty()}) {
                nodes { id title startsAt endsAt rooms { name } speakers { name photoUrl } }
                pageInfo { endCursor }
            }
        }"""
    }
}

/** As the session page writes it: `Thu 29 Oct, 10:30–11:10`. */
internal fun linkTime(start: LocalDateTime, end: LocalDateTime): String =
    start.format(DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.US)) + "–" + end.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

/** Arguments: `<channels> <out> [conference]`. */
object LinkImagesMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val server = System.getenv("CONFETTI_SERVER") ?: "https://confetti-app.dev"
        val drawn = LinkImages(File(args[0]), ConfettiApi(server)).update(File(args[1]), LocalDate.now(), args.getOrNull(2))
        println("link images: $drawn drawn")
    }
}
