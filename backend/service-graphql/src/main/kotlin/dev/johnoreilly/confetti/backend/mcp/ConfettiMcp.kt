package dev.johnoreilly.confetti.backend.mcp

import dev.johnoreilly.confetti.backend.SourceContext
import dev.johnoreilly.confetti.backend.graphql.Conference
import dev.johnoreilly.confetti.backend.graphql.DataSource
import dev.johnoreilly.confetti.backend.graphql.Session
import dev.johnoreilly.confetti.backend.graphql.Speaker
import dev.johnoreilly.confetti.backend.share.SessionSharePage
import dev.johnoreilly.confetti.livery.ConferenceSeries
import dev.johnoreilly.confetti.livery.Input
import dev.johnoreilly.confetti.livery.LinkImages
import dev.johnoreilly.confetti.livery.SessionContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Confetti for any agent, as a Model Context Protocol server: the conferences, their sessions and
 * their speakers, read-only. It is the server-side twin of the web app's WebMCP tools
 * (`ConferenceTools` in `shared`) and of the Android app's AppFunctions, which the app's own ADK and
 * ML Kit assistants call, for an outside agent that has neither a browser tab nor the system's
 * permission to call another app's functions: it only needs the URL.
 *
 * Transport-free: [handle] takes one JSON-RPC message and gives its response, so the HTTP route
 * (`POST /mcp`, the protocol's Streamable HTTP transport answering in plain JSON) is a few lines and
 * the tests need no server. There are no sessions and no streams: every request stands alone, so
 * any instance can answer it.
 */
class ConfettiMcp(
  /** Every conference, latest first. */
  private val conferences: () -> List<Conference>,
  /** A conference's data, or null when there is no such conference. */
  private val source: (conference: String) -> DataSource?,
  /** Where the Livery catalogs are served: `<catalogsUrl>/<series>/manifest.json`. */
  private val catalogsUrl: String = LinkImages.PUBLISHED,
) {
  private class Tool(
    val name: String,
    val title: String,
    val description: String,
    val inputSchema: JsonObject,
    val call: suspend (JsonObject) -> Result,
  )

  /** What a tool found, and the links to show with it. */
  private class Result(val value: JsonObject, val links: List<Link> = emptyList())

  private class Link(val uri: String, val name: String, val mimeType: String)

  private val tools = listOf(
    Tool(
      name = "list_conferences",
      title = "List conferences",
      description = "Lists the conferences Confetti has, latest first, with their ids, dates and time zones. " +
        "Every other tool needs a conference's id from here.",
      inputSchema = schema {
        property("query", "Words from the conference's name, such as \"kotlinconf\" or \"london 2026\". Leave out for the latest.")
      },
      call = ::listConferences,
    ),
    Tool(
      name = "search_sessions",
      title = "Search sessions",
      description = "Searches a conference's sessions by title, tags, speakers and description, best match first, " +
        "and gives each one's id, time, room and speakers. Without a query it lists them in time order. " +
        "Times are in the conference's own time zone.",
      inputSchema = schema("conference") {
        property("conference", CONFERENCE)
        property("query", "One to three keywords: a topic, technology or person. A session matches when it has any of them.")
        property("day", "Only sessions on this day, as YYYY-MM-DD.")
        property("offset", OFFSET, type = "integer")
      },
      call = ::searchSessions,
    ),
    Tool(
      name = "get_session",
      title = "Get a session",
      description = "Gives one session in full: its description, speakers, room, time, a link that opens it in the " +
        "Confetti app (or on the web), and its card to show the user: as a picture, and as a Livery card " +
        "(a Remote Compose design and its data) for a client that can draw one at its own size.",
      inputSchema = schema("conference", "session_id") {
        property("conference", CONFERENCE)
        property("session_id", "The session's id, from search_sessions.")
      },
      call = ::getSession,
    ),
    Tool(
      name = "search_speakers",
      title = "Search speakers",
      description = "Searches a conference's speakers by name, company, job and bio, and gives the titles of their sessions.",
      inputSchema = schema("conference", "query") {
        property("conference", CONFERENCE)
        property("query", "One to three keywords: a name, company or topic.")
        property("offset", OFFSET, type = "integer")
      },
      call = ::searchSpeakers,
    ),
  )

  /** Answers one JSON-RPC message; null for a notification, which gets no answer. */
  suspend fun handle(message: JsonObject): JsonObject? {
    val id = message["id"] ?: return null
    val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
    return when (val method = (message["method"] as? JsonPrimitive)?.contentOrNull) {
      "initialize" -> result(id) {
        val asked = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
        put("protocolVersion", asked?.takeIf { it in PROTOCOL_VERSIONS } ?: PROTOCOL_VERSIONS.first())
        putJsonObject("capabilities") { putJsonObject("tools") { put("listChanged", false) } }
        putJsonObject("serverInfo") {
          put("name", "confetti")
          put("title", "Confetti")
          put("version", "1")
        }
        put("instructions", INSTRUCTIONS)
      }

      "ping" -> result(id) {}

      "tools/list" -> result(id) {
        putJsonArray("tools") {
          tools.forEach { tool ->
            addJsonObject {
              put("name", tool.name)
              put("title", tool.title)
              put("description", tool.description)
              put("inputSchema", tool.inputSchema)
              putJsonObject("annotations") {
                put("title", tool.title)
                put("readOnlyHint", true)
                put("openWorldHint", false)
              }
            }
          }
        }
      }

      "tools/call" -> {
        val name = (params["name"] as? JsonPrimitive)?.contentOrNull
        val tool = tools.firstOrNull { it.name == name }
          ?: return error(id, INVALID_PARAMS, "Unknown tool: $name")
        val arguments = params["arguments"] as? JsonObject ?: JsonObject(emptyMap())
        // A tool's failure is a result the model reads and can correct, not a protocol error.
        val outcome = try {
          withContext(Dispatchers.IO) { tool.call(arguments) }
        } catch (e: CancellationException) {
          throw e
        } catch (e: IllegalArgumentException) {
          return result(id) {
            putJsonArray("content") { addJsonObject { put("type", "text"); put("text", e.message ?: "Bad arguments") } }
            put("isError", true)
          }
        }
        result(id) {
          putJsonArray("content") {
            addJsonObject { put("type", "text"); put("text", outcome.value.toString()) }
            outcome.links.forEach { link ->
              addJsonObject {
                put("type", "resource_link")
                put("uri", link.uri)
                put("name", link.name)
                put("mimeType", link.mimeType)
              }
            }
          }
          put("structuredContent", outcome.value)
        }
      }

      else -> error(id, METHOD_NOT_FOUND, "Method not found: $method")
    }
  }

  private fun listConferences(arguments: JsonObject): Result {
    val words = terms(arguments.text("query").orEmpty())
    val matching = conferences().filter { conference ->
      words.all { it in conference.name.lowercase() || it in conference.id.lowercase() }
    }
    return Result(buildJsonObject {
      put("total", matching.size)
      putJsonArray("conferences") {
        matching.take(MAX_CONFERENCES).forEach { conference ->
          addJsonObject {
            put("id", conference.id)
            put("name", conference.name)
            put("timezone", conference.timezone)
            putJsonArray("days") { conference.days.forEach { add(it.toString()) } }
          }
        }
      }
    })
  }

  private fun searchSessions(arguments: JsonObject): Result {
    val programme = programme(arguments)
    val day = arguments.text("day")
    val days = programme.conference.days.map { it.toString() }
    require(day == null || day in days) { "${programme.conference.name} has no day $day. Its days are ${days.joinToString()}." }
    val words = terms(arguments.text("query").orEmpty())
    val onDay = programme.sessions.filter { day == null || it.session.startsAt.date.toString() == day }
    val found = if (words.isEmpty()) {
      onDay.sortedBy { it.session.startsAt }
    } else {
      onDay.map { it to it.score(words) }.filter { it.second > 0 }
        .sortedWith(compareByDescending<Pair<Talk, Int>> { it.second }.thenBy { it.first.session.startsAt })
        .map { it.first }
    }
    val offset = arguments.offset()
    return Result(buildJsonObject {
      page(programme, found.size, offset)
      putJsonArray("sessions") {
        found.drop(offset).take(MAX_RESULTS).forEach { talk ->
          addJsonObject {
            summary(talk)
            talk.session.description?.let { put("excerpt", it.excerpt()) }
          }
        }
      }
    })
  }

  private fun getSession(arguments: JsonObject): Result {
    val programme = programme(arguments)
    val id = requireNotNull(arguments.text("session_id")) { "Pass session_id, from search_sessions." }
    val talk = requireNotNull(programme.sessions.firstOrNull { it.session.id == id }) {
      "${programme.conference.name} has no session $id. Use search_sessions to find its id."
    }
    val url = SessionSharePage.sessionUrl(programme.conference.id, id)
    // The session's Livery card, drawn by the server (the picture its shared link shows).
    val picture = "${SessionSharePage.BASE_URL}/images/session/${programme.conference.id}/$id"
    return Result(
      value = buildJsonObject {
        put("conference", programme.conference.id)
        put("timezone", programme.conference.timezone)
        summary(talk)
        talk.session.description?.let { put("description", it) }
        put("type", talk.session.type)
        talk.session.recordingUrl?.let { put("recording", it) }
        put("url", url)
        put("picture", picture)
        put("card", card(programme.conference.id, talk))
      },
      links = listOf(
        Link(url, talk.session.title, "text/html"),
        Link(picture, "${talk.session.title}, ${programme.conference.name}", "image/png"),
      ),
    )
  }

  private fun searchSpeakers(arguments: JsonObject): Result {
    val programme = programme(arguments)
    val words = terms(requireNotNull(arguments.text("query")) { "Pass a query: a name, company or topic." })
    val titles = programme.sessions
      .flatMap { talk -> talk.speakers.map { it.id to talk.session.title } }
      .groupBy({ it.first }, { it.second })
    val found = programme.speakers
      .map { speaker ->
        speaker to words.sumOf { word ->
          (if (word in speaker.name.lowercase()) 5 else 0) +
            (if (word in speaker.company.orEmpty().lowercase()) 3 else 0) +
            (if (word in speaker.tagline.orEmpty().lowercase()) 2 else 0) +
            (if (word in speaker.bio.orEmpty().lowercase()) 1 else 0)
        }
      }
      .filter { it.second > 0 }
      .sortedWith(compareByDescending<Pair<Speaker, Int>> { it.second }.thenBy { it.first.name })
      .map { it.first }
    val offset = arguments.offset()
    return Result(buildJsonObject {
      page(programme, found.size, offset)
      putJsonArray("speakers") {
        found.drop(offset).take(MAX_RESULTS).forEach { speaker ->
          addJsonObject {
            put("id", speaker.id)
            put("name", speaker.name)
            speaker.company?.let { put("company", it) }
            speaker.tagline?.let { put("tagline", it) }
            speaker.bio?.let { put("bio", it.excerpt()) }
            putJsonArray("sessions") { titles[speaker.id].orEmpty().forEach { add(it) } }
          }
        }
      }
    })
  }

  /**
   * The session as a Livery card: the contract, its data, and the signed catalog that holds the
   * designs. The server does not choose the design. The client that draws it does, by asking the
   * catalog with these tags and facts plus its own form factor (`form=watch`), its size and its
   * player, as Confetti's own apps do: so a watch draws the watch's card and a phone the phone's,
   * from one answer.
   */
  private fun card(conference: String, talk: Talk): JsonObject {
    val series = ConferenceSeries.catalogFor(conference, (ConferenceSeries.ALL + ConferenceSeries.BASE).toSet())
    val speakers = talk.speakers.take(SessionContract.MAX_SPEAKERS)
    return buildJsonObject {
      put("type", "livery")
      put("contract", SessionContract.ref)
      put("catalog", "$catalogsUrl/$series/manifest.json")
      putJsonObject("tags") { put(ConferenceSeries.TAG, series) }
      putJsonObject("facts") { ConferenceSeries.facts(conference).forEach { (fact, value) -> put(fact, value) } }
      put("data", SessionContract.data(buildMap {
        put(SessionContract.title, talk.session.title.clip(SessionContract.title))
        put(SessionContract.speakers, speakers.joinToString { it.name }.clip(SessionContract.speakers))
        put(SessionContract.room, talk.rooms.joinToString().clip(SessionContract.room))
        put(SessionContract.time, "${talk.session.startsAt.time.hhmm()} – ${talk.session.endsAt.time.hhmm()}")
        talk.session.tags.firstOrNull()?.let { put(SessionContract.tag, it.clip(SessionContract.tag)) }
        // An agent's client has no Confetti account to bookmark with.
        put(SessionContract.bookmarkable, false)
        put(SessionContract.speakerList, speakers.map {
          mapOf(SessionContract.speakerName to it.name.clip(SessionContract.speakerName), SessionContract.speakerId to it.id)
        })
      }))
    }
  }

  /** A session with what its ids point to. */
  private class Talk(val session: Session, val speakers: List<Speaker>, val rooms: List<String>) {
    fun score(words: List<String>): Int = words.sumOf { word ->
      (if (word in session.title.lowercase()) 5 else 0) +
        (if (session.tags.any { word in it.lowercase() }) 4 else 0) +
        (if (speakers.any { word in it.name.lowercase() }) 3 else 0) +
        (if (word in session.description.orEmpty().lowercase()) 1 else 0)
    }
  }

  private class Programme(val conference: Conference, val sessions: List<Talk>, val speakers: List<Speaker>)

  private fun programme(arguments: JsonObject): Programme {
    val id = requireNotNull(arguments.text("conference")) { "Pass conference: an id from list_conferences." }
    val source = requireNotNull(source(id)) { "There is no conference $id. Use list_conferences to find its id." }
    val context = SourceContext(source)
    val sessions = buildList {
      var after: String? = null
      do {
        val page = source.sessions(PAGE, after, null, null)
        addAll(page.nodes)
        after = page.pageInfo.endCursor
      } while (after != null && size < MAX_SESSIONS)
    }
    val speakers = buildList {
      var after: String? = null
      do {
        val page = source.speakers(PAGE, after)
        addAll(page.nodes)
        after = page.pageInfo.endCursor
      } while (after != null && size < MAX_SESSIONS)
    }
    return Programme(
      conference = source.conference(),
      sessions = sessions.map { session -> Talk(session, session.speakers(context), session.rooms(context).map { it.name }) },
      speakers = speakers,
    )
  }

  private fun JsonObjectBuilder.page(programme: Programme, total: Int, offset: Int) {
    put("conference", programme.conference.id)
    put("timezone", programme.conference.timezone)
    put("total", total)
    if (offset + MAX_RESULTS < total) put("next_offset", offset + MAX_RESULTS)
  }

  private fun JsonObjectBuilder.summary(talk: Talk) {
    put("id", talk.session.id)
    put("title", talk.session.title)
    put("starts", talk.session.startsAt.toString())
    put("ends", talk.session.endsAt.toString())
    if (talk.rooms.isNotEmpty()) put("room", talk.rooms.joinToString(", "))
    putJsonArray("speakers") { talk.speakers.forEach { add(it.name) } }
    if (talk.session.tags.isNotEmpty()) putJsonArray("tags") { talk.session.tags.forEach { add(it) } }
  }

  private fun result(id: JsonElement, build: JsonObjectBuilder.() -> Unit) = buildJsonObject {
    put("jsonrpc", "2.0")
    put("id", id)
    putJsonObject("result", build)
  }

  companion object {
    /** The protocol revisions this server speaks, newest first. */
    val PROTOCOL_VERSIONS = listOf("2025-11-25", "2025-06-18", "2025-03-26")

    const val PARSE_ERROR = -32700
    const val INVALID_REQUEST = -32600
    const val METHOD_NOT_FOUND = -32601
    const val INVALID_PARAMS = -32602

    private const val MAX_CONFERENCES = 20
    private const val MAX_RESULTS = 10
    private const val MAX_SESSIONS = 5000
    private const val PAGE = 500
    private const val EXCERPT = 240

    private const val CONFERENCE = "The conference's id, from list_conferences."
    private const val OFFSET = "How many results to skip, to read on: the next_offset of the last answer."

    private const val INSTRUCTIONS =
      "Confetti holds the programmes of developer conferences. Start with list_conferences to get a " +
        "conference's id, then search its sessions or speakers, and call get_session for a session's full " +
        "description, its link and a picture of its card. Everything here only reads."

    fun error(id: JsonElement?, code: Int, message: String) = buildJsonObject {
      put("jsonrpc", "2.0")
      put("id", id ?: JsonNull)
      putJsonObject("error") {
        put("code", code)
        put("message", message)
      }
    }

    private fun terms(query: String): List<String> =
      query.lowercase().split(Regex("[^\\p{L}\\p{N}+#.]+")).filter { it.isNotBlank() }

    private fun String.excerpt(): String =
      if (length <= EXCERPT) this else take(EXCERPT).substringBeforeLast(' ') + "…"

    private fun String.clip(input: Input): String = input.maxLength?.let { max -> if (length <= max) this else take(max - 1) + "…" } ?: this

    private fun LocalTime.hhmm(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

    private fun JsonObject.text(name: String): String? =
      (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonObject.offset(): Int {
      val offset = (this["offset"] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: 0
      require(offset >= 0) { "offset can't be negative." }
      return offset
    }

    private class SchemaBuilder {
      val properties = mutableMapOf<String, JsonObject>()
      fun property(name: String, description: String, type: String = "string") {
        properties[name] = buildJsonObject {
          put("type", type)
          put("description", description)
        }
      }
    }

    private fun schema(vararg required: String, build: SchemaBuilder.() -> Unit): JsonObject {
      val builder = SchemaBuilder().apply(build)
      return buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(builder.properties))
        if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(it) } }
        put("additionalProperties", false)
      }
    }
  }
}
