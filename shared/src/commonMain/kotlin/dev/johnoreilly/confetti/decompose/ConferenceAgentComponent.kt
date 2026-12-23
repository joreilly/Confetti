package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.AgentUi
import dev.johnoreilly.confetti.agent.AnswerLayout
import dev.johnoreilly.confetti.agent.CardChoice
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.followUpPrompts
import dev.johnoreilly.confetti.agent.isOnlyAList
import dev.johnoreilly.confetti.agent.layoutFor
import dev.johnoreilly.confetti.agent.mayBeOnlyAList
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

interface ConferenceAgentComponent {
    val conference: String
    val uiState: Value<UiState>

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

@OptIn(DelicateCoroutinesApi::class)
class DefaultConferenceAgentComponent(
    componentContext: ComponentContext,
    override val conference: String,
    private val user: User?,
    private val onSessionSelected: (id: String) -> Unit,
    private val onSpeakerSelected: (id: String) -> Unit,
) : ConferenceAgentComponent, KoinComponent, ComponentContext by componentContext {

    private val assistant: ConferenceAssistant? = getKoin().getOrNull<ConferenceAssistant>()?.current
    private val repository: ConfettiRepository by inject()
    private val coroutineScope = coroutineScope()

    private val state = MutableStateFlow(initialState())

    override val uiState: Value<ConferenceAgentComponent.UiState> =
        state.asValue(lifecycle = lifecycle)

    private var chat: ConferenceAssistant.Chat? = null
    private var unavailableReason: String? = null

    init {
        // The entry point is only shown where the assistant is available, but the developer
        // option to force it on lands here anyway: say why it can't answer rather than failing
        // on the first question.
        coroutineScope.launch {
            val reason = when (val availability = assistant?.availability()) {
                null -> "The conference assistant isn't available on this platform."
                is ConferenceAssistant.Availability.Unavailable -> availability.reason
                ConferenceAssistant.Availability.Available -> null
                ConferenceAssistant.Availability.NeedsDownload -> {
                    state.update {
                        it.copy(isInputEnabled = false, modelDownload = ConferenceAgentComponent.ModelDownload())
                    }
                    null
                }
            }
            if (reason != null) {
                unavailableReason = reason
                state.update {
                    it.copy(
                        messages = it.messages + ConferenceAgentComponent.Message.Error(reason),
                        isInputEnabled = false,
                    )
                }
            }
        }
        lifecycle.doOnDestroy {
            val current = chat
            chat = null
            // The component's scope is cancelled by now; closing the chat must still happen.
            if (current != null) GlobalScope.launch { current.close() }
        }
    }

    override fun updateInputText(text: String) {
        state.update { it.copy(inputText = text) }
    }

    override fun sendMessage() {
        val input = state.value.inputText.trim()
        if (input.isEmpty() || state.value.isLoading || unavailableReason != null || state.value.modelDownload != null) return
        val assistant = assistant ?: return

        state.update {
            it.copy(
                messages = it.messages + ConferenceAgentComponent.Message.User(input),
                inputText = "",
                isInputEnabled = false,
                isLoading = true,
                followUps = emptyList(),
            )
        }

        coroutineScope.launch {
            val chat = chat ?: assistant.startChat(conference).also { chat = it }
            // An answer that cards may replace, held back until it is known whether they do: shown as
            // it streams, it would vanish when they arrive.
            var heldBack: ConferenceAssistant.Event.Answer? = null
            fun showHeldBack() {
                heldBack?.let { answer -> state.update { it.copy(messages = it.messages.withEvent(answer)) } }
                heldBack = null
            }
            try {
                val results = mutableListOf<ConferenceAssistant.Event.ToolResult>()
                var answer: String? = null
                var ui: AgentUi? = null
                chat.ask(input).collect { event ->
                    if (event is ConferenceAssistant.Event.ToolResult) results += event
                    if (event is ConferenceAssistant.Event.Answer) answer = event.text
                    if (event is ConferenceAssistant.Event.Ui) ui = event.ui
                    if (event is ConferenceAssistant.Event.Answer && mayBeOnlyAList(results)) {
                        heldBack = event
                    } else {
                        state.update { it.copy(messages = it.messages.withEvent(event)) }
                    }
                }
                val text = answer
                val written = ui
                if (written != null) {
                    // The model's own UI is the answer's: the app adds no cards to it.
                    showHeldBack()
                    state.update { it.copy(messages = it.messages + ConferenceAgentComponent.Message.Ui(written)) }
                } else if (text != null) {
                    // Written by the assistant's model where it can, else by the app.
                    val laidOut = chat.layout(input, text, results)
                    val layout = laidOut ?: layoutFor(results, text)
                    val choice = layout.toChoice()
                    val cards = loadCards(choice)?.let { it.copy(layout = (layout ?: it.layout).showing(it.layout.cards)) }
                    // The app only picks what the answer names; a model could leave some of it out.
                    if (cards != null && laidOut == null && cards.showAll(choice) && isOnlyAList(results, text, choice)) {
                        state.update { it.copy(messages = it.messages.withCardsAsAnswer(cards)) }
                    } else {
                        showHeldBack()
                        if (cards != null) state.update { it.copy(messages = it.messages + cards) }
                    }
                }
                state.update {
                    val questions = it.messages.filterIsInstance<ConferenceAgentComponent.Message.User>()
                    it.copy(followUps = followUpPrompts(results, questions.map { question -> question.text }))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showHeldBack()
                state.update {
                    it.copy(
                        messages = it.messages +
                            ConferenceAgentComponent.Message.Error("Error: ${e.message ?: e::class.simpleName}"),
                    )
                }
            } finally {
                state.update { it.copy(isInputEnabled = true, isLoading = false) }
            }
        }
    }

    override fun restartChat() {
        if (state.value.isLoading || unavailableReason != null || state.value.modelDownload != null) return
        val current = chat
        chat = null
        coroutineScope.launch { current?.close() }
        state.value = initialState()
    }

    override fun downloadModel() {
        val assistant = assistant ?: return
        val download = state.value.modelDownload ?: return
        if (download.progress != null) return
        fun show(download: ConferenceAgentComponent.ModelDownload) = state.update { it.copy(modelDownload = download) }
        show(ConferenceAgentComponent.ModelDownload(progress = 0f))
        coroutineScope.launch {
            try {
                assistant.download().collect { show(ConferenceAgentComponent.ModelDownload(progress = it)) }
                state.update { it.copy(modelDownload = null, isInputEnabled = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(ConferenceAgentComponent.ModelDownload(failed = true))
            }
        }
    }

    override fun onSessionClicked(id: String) = onSessionSelected(id)

    override fun onSpeakerClicked(id: String) = onSpeakerSelected(id)

    /**
     * [choice] in full, as the conference's cards draw it: the tools' own results leave out what the
     * model doesn't need. Read with the queries the tools search, so from the cache they filled; one
     * that can't be read is left out, and the answer then says it in words. Null when there is
     * nothing to show.
     */
    private suspend fun loadCards(choice: CardChoice): ConferenceAgentComponent.Message.Cards? {
        val sessions = if (choice.sessionIds.isEmpty()) emptyList() else {
            val all = repository.sessions(conference, user?.uid, user, FetchPolicy.CacheFirst)
                .data?.sessions?.nodes.orEmpty().map { it.sessionDetails }.associateBy { it.id }
            choice.sessionIds.mapNotNull(all::get)
        }
        val speakers = if (choice.speakerIds.isEmpty()) emptyList() else {
            val all = repository.conferenceData(conference, FetchPolicy.CacheFirst)
                .data?.speakers?.nodes.orEmpty().map { it.speakerDetails }.associateBy { it.id }
            choice.speakerIds.mapNotNull(all::get)
        }
        if (sessions.isEmpty() && speakers.isEmpty()) return null
        return ConferenceAgentComponent.Message.Cards(sessions, speakers)
    }

    private fun initialState() = ConferenceAgentComponent.UiState(
        userPhotoUrl = user?.photoUrl,
        messages = listOf(ConferenceAgentComponent.Message.System(assistant?.description ?: DESCRIPTION)),
    )

    private companion object {
        const val DESCRIPTION =
            "Hi, I'm a conference assistant. Ask me about sessions, speakers and topics at this conference."
    }
}

private fun AnswerLayout?.toChoice() = CardChoice(
    sessionIds = this?.cards.orEmpty().filter { !it.isSpeaker }.map { it.id },
    speakerIds = this?.cards.orEmpty().filter { it.isSpeaker }.map { it.id },
)

private fun ConferenceAgentComponent.Message.Cards.showAll(choice: CardChoice): Boolean =
    sessions.size == choice.sessionIds.size && speakers.size == choice.speakerIds.size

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
