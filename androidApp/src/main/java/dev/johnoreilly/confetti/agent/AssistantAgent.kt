package dev.johnoreilly.confetti.agent

import com.apollographql.cache.normalized.FetchPolicy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import dev.johnoreilly.confetti.functions.BaseConfettiAppFunctionService
import java.time.LocalDate

// What the assistant's engines share: the agent's instructions, its tools, and reading their results.

/** What every engine's agent is told: who it helps, and how to use the tools. */
internal suspend fun assistantInstructions(repository: ConfettiRepository, conferenceId: String): String {
    val conference = repository.conferences(FetchPolicy.CacheFirst).data?.conferences
        ?.firstOrNull { it.id == conferenceId }
    val about = if (conference != null) {
        "the ${conference.name} conference, which runs on ${conference.days.joinToString()} " +
            "(time zone ${conference.timezone})"
    } else {
        "the conference with ID $conferenceId"
    }
    return """
        You help people at $about find sessions and speakers, using Confetti's tools.
        Today is ${LocalDate.now()}.
        Never invent sessions, speakers, times or rooms: look them up with the tools.
        Leave out conferenceId: the tools default to this conference.
        For a topic, a speaker's name or a day, call searchSessions with a few keywords as
        query (and day as an ISO date when the user names one). Try other keywords if it finds
        nothing. Call getSession for a session's description.
        For a speaker's bio, call getSpeaker with their ID from searchSessions or
        searchSpeakers; never make up an ID. To find a speaker by name, call searchSpeakers.
        The user's bookmarks: listBookmarks, addBookmark and removeBookmark, with a session ID
        from searchSessions. They need the user to be signed in.
        Keep answers short. Name each session by its title, with its speakers, start time and
        room. To list several sessions, put each on its own line, starting with its title. When
        asked who is speaking, list the speakers instead, each line starting with their name.
    """.trimIndent()
}

/** The AppFunctions the agent may call, by name. */
internal val AGENT_FUNCTIONS = listOf(
    "searchSessions",
    "getSession",
    "searchSpeakers",
    "getSpeaker",
    "listBookmarks",
    "addBookmark",
    "removeBookmark",
    "getVenue",
)

/**
 * [AGENT_FUNCTIONS] as AppFunction IDs, which the AppFunctions compiler makes "class#function"
 * from the source name of [BaseConfettiAppFunctionService]. Spelled out rather than taken from
 * the class: R8 merges that class into the generated service, so its runtime name differs in a
 * release build. AgentFunctionsTest checks these against the generated IDs.
 */
internal val AGENT_FUNCTION_IDS = AGENT_FUNCTIONS.map {
    "dev.johnoreilly.confetti.functions.BaseConfettiAppFunctionService#$it"
}

/**
 * The sessions or speakers in an AppFunction's response, which has the function's return value
 * under "result": a list for the searches and bookmarks, one object for getSession and getSpeaker.
 */
internal fun Map<String, Any?>.toToolResult(function: String): Event.ToolResult {
    val items = when (val result = this["result"]) {
        is List<*> -> result
        else -> listOf(result)
    }.filterIsInstance<Map<*, *>>()
    return when (function) {
        "searchSessions", "getSession", "listBookmarks" -> Event.ToolResult(
            sessions = items.mapNotNull { session ->
                Event.Session(
                    id = session.string("id") ?: return@mapNotNull null,
                    title = session.string("title") ?: return@mapNotNull null,
                    speakers = session.maps("speakers").mapNotNull { it.string("name") },
                    tags = (session["tags"] as? List<*>).orEmpty().mapNotNull { it?.toString() },
                )
            },
            isListing = function != "getSession",
        )
        "searchSpeakers", "getSpeaker" -> Event.ToolResult(
            speakers = items.mapNotNull { speaker ->
                Event.Speaker(
                    id = speaker.string("id") ?: return@mapNotNull null,
                    name = speaker.string("name") ?: return@mapNotNull null,
                    sessions = speaker.maps("sessions").mapNotNull { it.string("title") },
                )
            },
            isListing = function != "getSpeaker",
        )
        else -> Event.ToolResult()
    }
}

private fun Map<*, *>.string(key: String): String? = this[key]?.toString()?.takeIf { it.isNotBlank() }

private fun Map<*, *>.maps(key: String): List<Map<*, *>> =
    (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

/** A tool call as the chat shows it, e.g. `searchSessions(query=AI)`. */
internal fun describeCall(function: String, args: Map<String, Any?>): String =
    "$function(${args.entries.filter { it.value != null }.joinToString { "${it.key}=${it.value}" }})"
