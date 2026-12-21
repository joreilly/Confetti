package dev.johnoreilly.confetti.agent

import kotlinx.coroutines.flow.Flow

/**
 * A conference assistant: an agent that answers questions about a conference's sessions and
 * speakers using the app's own data.
 *
 * Android provides one (an on-device agent, Gemini Nano through ML Kit, whose tools are the app's
 * AppFunctions); other platforms bind none, and the app hides the assistant there.
 */
interface ConferenceAssistant {

    /** The assistant's greeting: what it can help with, and how it works. */
    val description: String

    /**
     * Whether the assistant can run on this device. May take a while the first time: it can wait
     * for the on-device model to download.
     */
    suspend fun availability(): Availability

    /** Starts a conversation about [conference]; close it when done with it. */
    fun startChat(conference: String): Chat

    interface Chat {
        /** Asks a question; the answer arrives as [Event]s, in the context of earlier questions. */
        fun ask(question: String): Flow<Event>

        /** Forgets the conversation and releases what it holds. */
        suspend fun close()
    }

    sealed interface Event {
        /** The agent called one of its tools; [description] is short, e.g. `searchSessions(query=AI)`. */
        data class ToolCall(val description: String) : Event

        /** The answer so far. [text] replaces any earlier [Answer] of the same reply. */
        data class Answer(val text: String) : Event
    }

    sealed interface Availability {
        data object Available : Availability
        data class Unavailable(val reason: String) : Availability
    }
}
