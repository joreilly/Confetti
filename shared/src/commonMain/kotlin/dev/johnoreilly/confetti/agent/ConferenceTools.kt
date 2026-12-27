package dev.johnoreilly.confetti.agent

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * What an agent outside the app can do with it: find conferences, search their sessions and
 * speakers, and open a session on the screen. The web app offers these to the visitor's own agent
 * through WebMCP. They only read: nothing here bookmarks, signs in or writes to an account.
 */
class ConferenceTools(
    private val conferences: suspend () -> List<Conference>,
    private val load: suspend (conference: String) -> ConferenceProgramme,
    /** The conference on the screen, if there is one: the one meant when a call names none. */
    private val shownConference: () -> String?,
    /** Shows a session, returning once it is on the screen. */
    private val openSession: suspend (conference: String, sessionId: String) -> Unit,
) {
    class Conference(val id: String, val name: String, val days: List<String>)

    class Tool(
        val name: String,
        /** For people, where an agent shows what it is calling. */
        val title: String,
        val description: String,
        val inputSchema: JsonObject,
        /** False when the call changes what the app shows. */
        val isReadOnly: Boolean,
        /** Fails with a message meant for the agent, saying what to do instead. */
        val call: suspend (arguments: JsonObject) -> JsonObject,
    )

    val all: List<Tool> = listOf(
        Tool(
            name = "list_conferences",
            title = "List conferences",
            description = "Lists the conferences Confetti has, latest first, with their ids and dates, and says which " +
                "one is on the screen. Use it to get the id of a conference other than the one shown.",
            inputSchema = schema {
                property("query", "Words from the conference's name, such as \"kotlinconf\" or \"london 2026\". Leave out for the latest.")
            },
            isReadOnly = true,
            call = ::listConferences,
        ),
        Tool(
            name = "search_sessions",
            title = "Search sessions",
            description = "Searches a conference's sessions by title, tags, speakers and description, best match first, " +
                "and gives each one's id, time, room and speakers. Without a query it lists them in time order. " +
                "Times are in the conference's own time zone.",
            inputSchema = schema {
                property("query", "One to three keywords: a topic, technology or person. A session matches when it has any of them.")
                property("day", "Only sessions on this day, as YYYY-MM-DD.")
                property("conference", CONFERENCE)
                property("offset", OFFSET, type = "integer")
            },
            isReadOnly = true,
            call = ::searchSessions,
        ),
        Tool(
            name = "search_speakers",
            title = "Search speakers",
            description = "Searches a conference's speakers by name, company, job, bio and what their sessions are " +
                "about, and gives the titles of their sessions. For who from a company speaks about a topic, pass both " +
                "role and query.",
            inputSchema = schema {
                property("query", "One to three keywords: a name or topic. Leave out to list everyone the role matches.")
                property("role", "Only speakers whose job title or company has all these words, such as \"google\".")
                property("conference", CONFERENCE)
                property("offset", OFFSET, type = "integer")
            },
            isReadOnly = true,
            call = ::searchSpeakers,
        ),
        Tool(
            name = "open_session",
            title = "Open a session",
            description = "Shows a session to the user in the app, and returns its full description. A session of " +
                "another conference switches the app to that conference.",
            inputSchema = schema("session_id") {
                property("session_id", "The session's id, from search_sessions.")
                property("conference", "The conference that search was for. Leave out for the one on the screen.")
            },
            isReadOnly = false,
            call = ::open,
        ),
    )

    private suspend fun listConferences(arguments: JsonObject): JsonObject {
        val words = queryTerms(arguments.text("query").orEmpty())
        val matching = conferences()
            .filter { conference -> words.all { it in conference.name.lowercase() || it in conference.id.lowercase() } }
            .sortedByDescending { it.days.firstOrNull().orEmpty() }
        return buildJsonObject {
            shownConference()?.let { put("shown", it) }
            put("total", matching.size)
            putJsonArray("conferences") {
                matching.take(MAX_CONFERENCES).forEach {
                    addJsonObject {
                        put("id", it.id)
                        put("name", it.name)
                        strings("days", it.days)
                    }
                }
            }
        }
    }

    private suspend fun searchSessions(arguments: JsonObject): JsonObject {
        val conference = conference(arguments)
        val programme = load(conference)
        val day = arguments.text("day")
        require(day == null || day in programme.days) {
            "${programme.name} has no day $day. Its days are ${programme.days.joinToString()}."
        }
        val offset = arguments.offset()
        val query = arguments.text("query").orEmpty()
        val found = programme.search(Lookup(query, day), MAX_RESULTS, offset)
        return result(conference, programme, found, offset) {
            putJsonArray("sessions") { found.talks.forEach { talk(it, it.description?.excerpt(query)) } }
        }
    }

    private suspend fun searchSpeakers(arguments: JsonObject): JsonObject {
        val query = arguments.text("query")
        val role = queryTerms(arguments.text("role").orEmpty())
        require(query != null || role.isNotEmpty()) { "Pass a query, a role or both." }
        val conference = conference(arguments)
        val programme = load(conference)
        val people = programme.people.filter { person -> role.all { it in queryTerms(person.role.orEmpty()) } }
        val offset = arguments.offset()
        val found = ConferenceProgramme(programme.name, programme.days, programme.talks, people)
            .search(Lookup(query.orEmpty(), people = true), MAX_RESULTS, offset)
        return result(conference, programme, found, offset) {
            putJsonArray("speakers") {
                found.people.forEach { person ->
                    addJsonObject {
                        put("id", person.id)
                        put("name", person.name)
                        person.role?.let { put("role", it) }
                        person.bio?.takeIf { it.isNotBlank() }?.let { put("bio", it.excerpt(query.orEmpty())) }
                        strings("sessions", person.talks)
                    }
                }
            }
        }
    }

    private suspend fun open(arguments: JsonObject): JsonObject {
        val id = requireNotNull(arguments.text("session_id")) { "session_id is missing: get it from search_sessions." }
        val conference = conference(arguments)
        val programme = load(conference)
        val talk = requireNotNull(programme.talks.find { it.id == id }) {
            "${programme.name} has no session with the id $id. Get it from search_sessions."
        }
        openSession(conference, id)
        return buildJsonObject {
            put("conference", conference)
            putJsonArray("opened") { talk(talk, talk.description) }
        }
    }

    /** The conference a call is about, which has to exist: an agent may well make up an id. */
    private suspend fun conference(arguments: JsonObject): String {
        val asked = arguments.text("conference") ?: return requireNotNull(shownConference()) {
            "No conference is on the screen. Pass one, with an id from list_conferences."
        }
        require(asked == shownConference() || conferences().any { it.id == asked }) {
            "There is no conference with the id $asked. Get it from list_conferences."
        }
        return asked
    }

    private fun result(
        conference: String,
        programme: ConferenceProgramme,
        found: Found,
        offset: Int,
        items: JsonObjectBuilder.() -> Unit,
    ) = buildJsonObject {
        put("conference", conference)
        put("conference_name", programme.name)
        strings("days", programme.days)
        put("total", found.total)
        val next = offset + found.talks.size + found.people.size
        if (next in offset + 1..<found.total) put("next_offset", next)
        items()
    }

    private fun JsonArrayBuilder.talk(talk: ConferenceProgramme.Talk, description: String?) = addJsonObject {
        put("id", talk.id)
        put("title", talk.title)
        put("day", talk.day)
        put("time", talk.time)
        talk.room?.let { put("room", it) }
        strings("speakers", talk.speakers)
        strings("tags", talk.tags)
        description?.takeIf { it.isNotBlank() }?.let { put("description", it) }
    }

    private companion object {
        const val CONFERENCE = "The conference's id, from list_conferences. Leave out for the one on the screen."

        const val OFFSET = "Skips this many results: pass next_offset from the last call to get the rest."

        /** Enough to choose from. `total` and `next_offset` tell the agent there is more. */
        const val MAX_RESULTS = 15
        const val MAX_CONFERENCES = 20
    }
}

/** The tools over the conferences [repository] reads. */
fun ConferenceTools(
    repository: ConfettiRepository,
    shownConference: () -> String?,
    openSession: suspend (conference: String, sessionId: String) -> Unit,
) = ConferenceTools(
    conferences = {
        val response = repository.conferences(FetchPolicy.CacheFirst)
        val data = response.data ?: throw (response.exception ?: IllegalStateException("The conferences couldn't be loaded."))
        data.conferences.map { ConferenceTools.Conference(it.id, it.name, it.days.map { day -> day.toString() }) }
    },
    load = { repository.programme(it) },
    shownConference = shownConference,
    openSession = openSession,
)

private fun schema(vararg required: String, properties: JsonObjectBuilder.() -> Unit) = buildJsonObject {
    put("type", "object")
    putJsonObject("properties", properties)
    if (required.isNotEmpty()) strings("required", required.asList())
    put("additionalProperties", false)
}

private fun JsonObjectBuilder.property(name: String, description: String, type: String = "string") = putJsonObject(name) {
    put("type", type)
    put("description", description)
}

private fun JsonObjectBuilder.strings(name: String, values: List<String>) = putJsonArray(name) { values.forEach { add(it) } }

/** The argument [name] as text, or null when it is missing or blank. A model may give an id as a number. */
private fun JsonObject.text(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }

private fun JsonObject.offset(): Int = text("offset")?.toIntOrNull()?.coerceAtLeast(0) ?: 0

/**
 * The start of a long description, and where that has none of the [query]'s words, the part that
 * does: otherwise nothing tells the agent why it was found.
 */
internal fun String.excerpt(query: String): String {
    val text = short(Int.MAX_VALUE)
    val start = text.short(SUMMARY_LENGTH)
    if (start == text) return text
    val terms = queryTerms(query).map { Regex("\\b${Regex.escape(it)}", RegexOption.IGNORE_CASE) }
    if (terms.any { it.containsMatchIn(start) }) return start
    val match = terms.mapNotNull { it.find(text)?.range?.first }.minOrNull() ?: return start
    val from = text.lastIndexOf(' ', match - MATCH_LENGTH / 3) + 1
    return "$start " + text.drop(from).short(MATCH_LENGTH)
}

private const val SUMMARY_LENGTH = 300
private const val MATCH_LENGTH = 150
