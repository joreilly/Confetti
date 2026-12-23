package dev.johnoreilly.confetti.agent

import kotlinx.coroutines.flow.Flow

/**
 * A language model that only takes text and returns text, with no tools of its own: what
 * [PromptConferenceAssistant] answers with. The web app's is Chrome's built-in model.
 */
interface PromptModel {
    suspend fun status(): Status

    /**
     * Downloads the model when [status] is [Status.Downloadable], giving the share done (0 to 1);
     * completes once it can be used, and fails if it can't. A browser may only allow this in
     * answer to a tap.
     */
    fun download(): Flow<Float>

    /** Starts a conversation that follows [instructions]. */
    suspend fun open(instructions: String): Session

    interface Session {
        /** One reply, whole. [jsonSchema] holds it to that shape. */
        suspend fun prompt(text: String, jsonSchema: String): String

        /** One reply as it is written: each value is the text so far. */
        fun stream(text: String): Flow<String>

        fun close()
    }

    enum class Status { Available, Downloadable, Unavailable }
}
