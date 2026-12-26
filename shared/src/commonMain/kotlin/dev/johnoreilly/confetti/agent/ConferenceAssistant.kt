package dev.johnoreilly.confetti.agent

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * A conference assistant: an agent that answers questions about a conference's sessions and
 * speakers using the app's own data.
 *
 * Android provides one (an on-device agent, Gemini Nano through ML Kit, whose tools are the app's
 * AppFunctions) and, as a developer option, a cloud one with the same tools; the web app provides
 * one where the browser has a model built in ([PromptConferenceAssistant]); other platforms bind
 * none, and the app hides the assistant there.
 */
interface ConferenceAssistant {

    /**
     * The assistant to talk to. One that offers a choice of engines returns the chosen one here:
     * hold on to it for a whole conversation, so that [description] stays true of what answers.
     */
    val current: ConferenceAssistant get() = this

    /** [current], once it is known which one was chosen: just after launch, [current] can still be the default. */
    suspend fun chosen(): ConferenceAssistant = current

    /** Whether [current] follows the [AssistantEngine] chosen in the developer settings. */
    val offersEngines: Boolean get() = false

    /** The assistant's greeting: what it can help with, and how it works. */
    val description: String

    /**
     * Whether the assistant can run on this device. May take a while the first time: it can wait
     * for the on-device model to download.
     */
    suspend fun availability(): Availability

    /**
     * Downloads the model when [availability] is [Availability.NeedsDownload], giving the share done
     * (0 to 1); completes once the assistant can answer, and fails if it can't. Call it in answer to
     * a tap: a browser refuses otherwise.
     */
    fun download(): Flow<Float> = emptyFlow()

    /**
     * Starts a conversation about [conference]; close it when done with it. [history] is what was
     * said before, oldest first, when it carries on one that the app had to drop.
     */
    fun startChat(conference: String, history: List<Exchange> = emptyList()): Chat

    /** A question and the answer it got. */
    data class Exchange(val question: String, val answer: String)

    interface Chat {
        /** Asks a question; the answer arrives as [Event]s, in the context of earlier questions. */
        fun ask(question: String): Flow<Event>

        /**
         * The cards to show under [answer], of what the tools found for [question], where this
         * assistant's model can choose and lay them out itself ([ModelLayout]). Null leaves it to the
         * app ([layoutFor]): always for a model too small for it, and when what it wrote is no use.
         */
        suspend fun layout(question: String, answer: String, results: List<Event.ToolResult>): AnswerLayout? = null

        /** Forgets the conversation and releases what it holds. */
        suspend fun close()
    }

    sealed interface Event {
        /** The agent called one of its tools; [description] is short, e.g. `searchSessions(query=AI)`. */
        data class ToolCall(val description: String) : Event

        /** The answer so far. [text] replaces any earlier [Answer] of the same reply. */
        data class Answer(val text: String) : Event

        /**
         * What a tool call found; both empty when it found nothing. [isListing] when the call only
         * looks things up to list them, rather than reading one in full or changing something.
         */
        data class ToolResult(
            val sessions: List<Session> = emptyList(),
            val speakers: List<Speaker> = emptyList(),
            val isListing: Boolean = false,
        ) : Event

        /** The UI the model wrote for this reply, checked: shown under the answer, in place of the app's own cards. */
        data class Ui(val ui: AgentUi) : Event

        /** A session a tool found. [speakers] are names, [time] is formatted, where the tool's result has it so. */
        data class Session(
            val id: String,
            val title: String,
            val speakers: List<String>,
            val tags: List<String>,
            val time: String? = null,
        )

        /** A speaker a tool found. [sessions] are titles, empty when the tool doesn't give them. */
        data class Speaker(val id: String, val name: String, val sessions: List<String>)
    }

    sealed interface Availability {
        data object Available : Availability

        /** It can run here once its model, which is large, is downloaded: ask first, then [download]. */
        data object NeedsDownload : Availability
        data class Unavailable(val reason: String) : Availability
    }
}
