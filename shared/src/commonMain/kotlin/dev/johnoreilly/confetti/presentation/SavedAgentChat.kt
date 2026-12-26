package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.ConferenceAssistant.Exchange
import dev.johnoreilly.confetti.presentation.ConferenceAgentComponent.Message
import kotlinx.serialization.Serializable

/** An [AgentChat] as the system keeps it while the app isn't running. */
@Serializable
internal data class SavedAgentChat(
    /** The description of the assistant it was had with. */
    val assistant: String,
    val messages: List<SavedMessage> = emptyList(),
    val draft: String = "",
    val followUps: List<String> = emptyList(),
)

@Serializable
internal sealed interface SavedMessage {
    val text: String

    @Serializable
    data class User(override val text: String) : SavedMessage

    @Serializable
    data class Agent(override val text: String) : SavedMessage

    @Serializable
    data class Error(override val text: String) : SavedMessage

    @Serializable
    data class ToolCall(override val text: String) : SavedMessage

    /** Only which cards: what they show is loaded again. [text] names them. */
    @Serializable
    data class Cards(val layout: AnswerLayout, val areTheAnswer: Boolean, override val text: String) : SavedMessage

    @Serializable
    data class Ui(val ui: AgentUi) : SavedMessage {
        override val text get() = ""
    }
}

/** Null for the greeting, which the assistant gives again. */
internal fun Message.toSaved(): SavedMessage? = when (this) {
    is Message.System -> null
    is Message.User -> SavedMessage.User(text)
    is Message.Agent -> SavedMessage.Agent(text)
    is Message.Error -> SavedMessage.Error(text)
    is Message.ToolCall -> SavedMessage.ToolCall(text)
    is Message.Cards -> SavedMessage.Cards(layout, areTheAnswer, text)
    is Message.Ui -> SavedMessage.Ui(ui)
}

/** The message as it is without its cards: nothing under an answer, their names in place of one. */
internal fun SavedMessage.withoutCards(): Message? = when (this) {
    is SavedMessage.User -> Message.User(text)
    is SavedMessage.Agent -> Message.Agent(text)
    is SavedMessage.Error -> Message.Error(text)
    is SavedMessage.ToolCall -> Message.ToolCall(text)
    is SavedMessage.Cards -> if (areTheAnswer) Message.Agent(text) else null
    is SavedMessage.Ui -> Message.Ui(ui)
}

/** The questions that were answered, with their answers. */
internal fun List<Message>.exchanges(): List<Exchange> = buildList {
    var question: String? = null
    var answer: String? = null
    fun add() {
        val asked = question
        val answered = answer
        if (asked != null && !answered.isNullOrBlank()) add(Exchange(asked, answered))
    }
    for (message in this@exchanges) when (message) {
        is Message.User -> {
            add()
            question = message.text
            answer = null
        }
        is Message.Agent -> answer = message.text
        is Message.Cards -> if (message.areTheAnswer) answer = message.text
        else -> Unit
    }
    add()
}

/**
 * The latest questions, with all that answers them, that fit in [limit] characters: the system
 * crashes an app that saves too much (about 1 MB, for all its screens).
 */
internal fun List<SavedMessage>.withinSavedSize(limit: Int = MAX_SAVED_CHARS): List<SavedMessage> {
    var start = size
    var total = 0
    for (index in indices.reversed()) {
        total += this[index].savedLength()
        if (total > limit) break
        if (index == 0 || this[index] is SavedMessage.User) start = index
    }
    return drop(start)
}

private fun SavedMessage.savedLength(): Int = text.length + when (this) {
    is SavedMessage.Ui -> ui.components.length + ui.data.length
    is SavedMessage.Cards -> layout.toString().length
    else -> 0
}

private const val MAX_SAVED_CHARS = 100_000
