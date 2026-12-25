package dev.johnoreilly.confetti.agent

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.johnoreilly.confetti.GetVenueQuery
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable

/**
 * A UI the assistant's model wrote for an answer, as [A2UI](https://a2ui.org), once the app has
 * checked it ([AssistantUi.check]): the message's [components], and the [data] they are bound to, both
 * JSON. The facts are all in [data], which the app fills.
 */
@Serializable
data class AgentUi(val components: String, val data: String)

/**
 * Lets a model large enough for it write its own UI for an answer: says what it can write, checks what
 * it wrote, and draws it. A model that isn't never sees any of this: its cards are an [AnswerLayout].
 */
interface AssistantUi {
    /** What to tell the model: the components and templates there are, and how to use them. */
    suspend fun instructions(): String

    /** What the app knows, for [check]: the only facts a UI can show. */
    class Facts(
        val sessions: List<SessionDetails>,
        val speakers: List<SpeakerDetails>,
        val venue: GetVenueQuery.Venue? = null,
        val conferenceName: String? = null,
        val conferenceDates: String? = null,
    )

    sealed interface Checked {
        data class Ok(val ui: AgentUi) : Checked

        /** Why it can't be shown, for the model to correct. */
        data class Refused(val problems: List<String>) : Checked
    }

    /** Checks the A2UI [components] the model wrote, and binds them to [facts]. */
    suspend fun check(components: String, facts: Facts): Checked

    /** [ui] ready to draw, and keeping its state, until [scope] ends. */
    fun surface(ui: AgentUi, scope: CoroutineScope): Surface

    interface Surface {
        @Composable
        fun Content(
            /** A button that asks the assistant something. */
            onAsk: (question: String) -> Unit,
            onOpenSession: (id: String) -> Unit,
            onOpenSpeaker: (id: String) -> Unit,
            modifier: Modifier,
        )
    }
}
