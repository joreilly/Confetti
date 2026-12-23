package dev.johnoreilly.confetti.agent

import android.content.Context
import android.os.Build
import android.util.Log
import com.apollographql.cache.normalized.FetchPolicy
import com.google.mlkit.genai.agent.Agent
import com.google.mlkit.genai.agent.AgentEvent
import com.google.mlkit.genai.agent.AgentRunner
import com.google.mlkit.genai.agent.AgentSession
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Content
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Availability
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Event
import dev.johnoreilly.confetti.functions.BaseConfettiAppFunctionService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

/**
 * The conference assistant on Android: an on-device agent (ML Kit GenAI agent API, Gemini Nano
 * through AICore) whose tools are Confetti's own AppFunctions, from
 * [dev.johnoreilly.confetti.functions.BaseConfettiAppFunctionService]: the same functions the
 * system offers to assistants.
 *
 * Needs Android 16 (AppFunctions) and a device that supports Gemini Nano; anywhere else
 * [availability] is [Availability.Unavailable] and the app hides the assistant.
 */
class MlKitConferenceAssistant(
    private val context: Context,
    private val repository: ConfettiRepository,
) : ConferenceAssistant {

    override val description: String =
        "Hi, I'm a conference assistant. I run on this device with Gemini Nano, using Confetti's " +
            "own session and speaker data. Ask me about sessions, speakers and topics at this conference."

    // App-wide, so a download started from one screen isn't cancelled by leaving it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val availability = scope.async(start = CoroutineStart.LAZY) { checkAvailability() }
    private val chatCount = AtomicInteger()

    override suspend fun availability(): Availability = availability.await()

    private suspend fun checkAvailability(): Availability {
        if (Build.VERSION.SDK_INT < 36) {
            return unavailable("AppFunctions need Android 16 (API 36); this is API ${Build.VERSION.SDK_INT}.")
        }
        // Everything ML Kit, getClient() included, stays inside the try: a failure here must hide
        // the assistant, never crash the app.
        var model: GenerativeModel? = null
        return try {
            model = Generation.getClient()
            when (val status = model.checkStatus()) {
                FeatureStatus.AVAILABLE -> Availability.Available
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> download(model)
                else -> unavailable("Gemini Nano isn't available on this device (status $status).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            unavailable("Couldn't check for Gemini Nano: ${e.message}")
        } finally {
            model?.close()
        }
    }

    private suspend fun download(model: GenerativeModel): Availability {
        var result: Availability = unavailable("Gemini Nano's download ended without completing.")
        model.download().collect { status ->
            when (status) {
                DownloadStatus.DownloadCompleted -> result = Availability.Available
                is DownloadStatus.DownloadFailed ->
                    result = unavailable("Gemini Nano's download failed: ${status.e.message}")
                else -> Unit
            }
        }
        return result
    }

    private fun unavailable(reason: String): Availability.Unavailable {
        Log.i(TAG, "Conference assistant unavailable: $reason")
        return Availability.Unavailable(reason)
    }

    override fun startChat(conference: String): ConferenceAssistant.Chat =
        Chat(conference, sessionId = "confetti-$conference-${chatCount.incrementAndGet()}")

    private inner class Chat(
        private val conference: String,
        private val sessionId: String,
    ) : ConferenceAssistant.Chat {
        private val mutex = Mutex()
        private var runner: AgentRunner? = null
        private var session: AgentSession? = null
        private var answered = false

        // Created on the first question: the instructions name the conference's dates, which
        // need a (cached) lookup.
        private suspend fun session(): AgentSession = mutex.withLock {
            session ?: AgentRunner(context, agent()).let { newRunner ->
                runner = newRunner
                newRunner.getOrCreateSession(sessionId).also { session = it }
            }
        }

        private suspend fun agent(): Agent = Agent.builder()
            .setName("Confetti")
            .setInstructions(instructions(conference))
            // Only these AppFunctions, not every one the app has: listSessions and listSpeakers
            // return the whole conference, more than Gemini Nano's context holds.
            .addAppFunctionIds(AGENT_FUNCTION_IDS)
            .setMaxTurns(8)
            .build()

        override fun ask(question: String): Flow<Event> = flow {
            val hasHistory = answered
            try {
                emitAll(answer(question))
            } catch (e: Exception) {
                if (!hasHistory || !e.isRequestTooLarge()) throw e
                // Every request carries the whole conversation, tool results included, and Gemini
                // Nano's context is small: a few searches fill it. Forget the conversation and ask
                // this question on its own, rather than failing until the user restarts the chat.
                Log.i(TAG, "The conversation no longer fits the model; starting it again")
                close()
                emitAll(answer(question))
            }
            answered = true
        }.flowOn(Dispatchers.Default)

        private fun answer(question: String): Flow<Event> = flow {
            var answer = ""
            session().runAsync(Content.builder().text(question).build()).collect { event ->
                when (event) {
                    is AgentEvent.FunctionCall -> emit(Event.ToolCall(event.describe()))
                    // Partial text may arrive as deltas or as the text so far: a partial that
                    // extends what we have replaces it, any other is appended; a complete
                    // message replaces the partials before it.
                    is AgentEvent.TextMessage -> {
                        answer = when {
                            !event.isPartial -> event.text
                            event.text.startsWith(answer) -> event.text
                            else -> answer + event.text
                        }
                        emit(Event.Answer(answer.trim()))
                    }
                    is AgentEvent.FunctionResponse -> emit(event.response.toToolResult(event.name.functionName()))
                    else -> Unit
                }
            }
        }

        override suspend fun close() {
            mutex.withLock {
                val current = session
                session = null
                try {
                    current?.delete()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Couldn't delete agent session $sessionId", e)
                }
                current?.close()
                runner?.close()
                runner = null
                answered = false
            }
        }
    }

    private suspend fun instructions(conferenceId: String): String {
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
            room.
        """.trimIndent()
    }

    private companion object {
        const val TAG = "ConfettiAssistant"
    }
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

/** Whether the model refused the prompt because it, with the conversation so far, is too long. */
internal fun Throwable.isRequestTooLarge(): Boolean = generateSequence(this) { it.cause }
    .any { it is GenAiException && it.errorCode == GenAiException.ErrorCode.REQUEST_TOO_LARGE }

// AppFunction IDs look like "package.Class#function"; the function name is enough to show.
private fun String.functionName() = substringAfterLast('#').substringAfterLast('.')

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
                    title = session.string("title") ?: return@mapNotNull null,
                    speakers = session.maps("speakers").mapNotNull { it.string("name") },
                    tags = (session["tags"] as? List<*>).orEmpty().mapNotNull { it?.toString() },
                )
            }
        )
        "searchSpeakers", "getSpeaker" -> Event.ToolResult(
            speakers = items.mapNotNull { speaker ->
                Event.Speaker(
                    name = speaker.string("name") ?: return@mapNotNull null,
                    sessions = speaker.maps("sessions").mapNotNull { it.string("title") },
                )
            }
        )
        else -> Event.ToolResult()
    }
}

private fun Map<*, *>.string(key: String): String? = this[key]?.toString()?.takeIf { it.isNotBlank() }

private fun Map<*, *>.maps(key: String): List<Map<*, *>> =
    (this[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

private fun AgentEvent.FunctionCall.describe(): String {
    val function = name.functionName()
    val args = args.entries.filter { it.value != null }.joinToString { "${it.key}=${it.value}" }
    return "$function($args)"
}
