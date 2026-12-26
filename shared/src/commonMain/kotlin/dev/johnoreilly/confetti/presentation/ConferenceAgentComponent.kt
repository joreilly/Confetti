package dev.johnoreilly.confetti.presentation

import androidx.lifecycle.SavedStateHandle
import androidx.savedstate.SavedState
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails

interface ConferenceAgentComponent {
    val conference: String
    val uiState: StateFlow<UiState>

    fun updateInputText(text: String)
    fun sendMessage()
    fun restartChat()

    /** Downloads the assistant's model, when [UiState.modelDownload] asks to. */
    fun downloadModel()
    fun onSessionClicked(id: String)
    fun onSpeakerClicked(id: String)

    sealed interface Message {
        val text: String

        data class User(override val text: String) : Message
        data class Agent(override val text: String) : Message
        data class System(override val text: String) : Message
        data class Error(override val text: String) : Message
        data class ToolCall(override val text: String) : Message

        /**
         * What an answer is about, from the app's own data: drawn as small cards under it, or in its
         * place when they [areTheAnswer].
         */
        data class Cards(
            val sessions: List<SessionDetails> = emptyList(),
            val speakers: List<SpeakerDetails> = emptyList(),
            val areTheAnswer: Boolean = false,
            /** How to show them: by default the sessions, then the speakers. */
            val layout: AnswerLayout = AnswerLayout(
                sessions.map { AnswerLayout.Card(it.id, isSpeaker = false) } +
                    speakers.map { AnswerLayout.Card(it.id, isSpeaker = true) },
            ),
        ) : Message {
            override val text get() = (sessions.map { it.title } + speakers.map { it.name }).joinToString()
        }

        /** The UI the assistant's model wrote for an answer. */
        data class Ui(val ui: AgentUi) : Message {
            override val text get() = ""
        }
    }

    data class UiState(
        val messages: List<Message>,
        val userPhotoUrl: String? = null,
        val inputText: String = "",
        val isInputEnabled: Boolean = true,
        val isLoading: Boolean = false,
        val isChatEnded: Boolean = false,
        /** Questions to offer after the latest answer; empty while answering or if that failed. */
        val followUps: List<String> = emptyList(),
        /** Set until the assistant's model is on the device; no question can be asked before. */
        val modelDownload: ModelDownload? = null,
    )

    /** [progress] is the share done (0 to 1), null before the download starts. */
    data class ModelDownload(val progress: Float? = null, val failed: Boolean = false)
}

@AssistedInject
class ConferenceAgentViewModel(
    @Assisted override val conference: String,
    @Assisted user: User?,
    @Assisted savedStateHandle: SavedStateHandle,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    repository: ConfettiRepository,
    conferenceAssistant: ConferenceAssistant?,
) : ViewModel(), ConferenceAgentComponent {

    private val chat = agentChat(
        conference, user, conferenceAssistant, repository,
        saved = savedStateHandle.get<SavedState>(KEY_CHAT)
            ?.let { decodeFromSavedState(SavedAgentChat.serializer(), it) },
    )

    init {
        savedStateHandle.setSavedStateProvider(KEY_CHAT) {
            encodeToSavedState(SavedAgentChat.serializer(), chat.save())
        }
    }

    override val uiState: StateFlow<ConferenceAgentComponent.UiState> = chat.state

    override fun onCleared() = chat.close()

    override fun updateInputText(text: String) = chat.updateInputText(text)

    override fun sendMessage() = chat.sendMessage()

    override fun restartChat() = chat.restart()

    override fun downloadModel() = chat.downloadModel()

    override fun onSessionClicked(id: String) = onSessionSelected(id)

    override fun onSpeakerClicked(id: String) = onSpeakerSelected(id)

    private companion object {
        const val KEY_CHAT = "chat"
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            savedStateHandle: SavedStateHandle,
            onSessionSelected: (id: String) -> Unit,
            onSpeakerSelected: (id: String) -> Unit,
        ): ConferenceAgentViewModel
    }
}

/** [cards] as the answer to the last question, in place of any words shown for it so far. */
internal fun List<ConferenceAgentComponent.Message>.withCardsAsAnswer(
    cards: ConferenceAgentComponent.Message.Cards,
): List<ConferenceAgentComponent.Message> {
    val lastUser = indexOfLast { it is ConferenceAgentComponent.Message.User }
    return filterIndexed { index, message -> index < lastUser || message !is ConferenceAgentComponent.Message.Agent } +
        cards.copy(areTheAnswer = true)
}

/**
 * Folds an assistant event into the conversation: a tool call is a message of its own, and an
 * answer replaces the agent message it extends (the one after the last user message), so a
 * streamed reply grows in place.
 */
internal fun List<ConferenceAgentComponent.Message>.withEvent(
    event: ConferenceAssistant.Event,
): List<ConferenceAgentComponent.Message> = when (event) {
    is ConferenceAssistant.Event.ToolCall -> this + ConferenceAgentComponent.Message.ToolCall(event.description)
    is ConferenceAssistant.Event.Answer -> {
        val answer = ConferenceAgentComponent.Message.Agent(event.text)
        val lastUser = indexOfLast { it is ConferenceAgentComponent.Message.User }
        val replyIndex = indexOfLast { it is ConferenceAgentComponent.Message.Agent }
        if (replyIndex > lastUser) {
            toMutableList().apply { set(replyIndex, answer) }
        } else {
            this + answer
        }
    }
    // Not shown itself: it decides the follow-up questions and the cards under the answer.
    is ConferenceAssistant.Event.ToolResult -> this
    // Shown once the answer above it is complete.
    is ConferenceAssistant.Event.Ui -> this
}
