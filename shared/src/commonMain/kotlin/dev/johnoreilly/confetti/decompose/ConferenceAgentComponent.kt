package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.agent.CardChoice
import dev.johnoreilly.confetti.agent.chooseCards
import dev.johnoreilly.confetti.agent.followUpPrompts
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

interface ConferenceAgentComponent {
    val conference: String
    val isLoggedIn: Boolean
    val uiState: Value<UiState>

    fun updateInputText(text: String)
    fun sendMessage()
    fun restartChat()
    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)
    fun onSessionClicked(id: String)
    fun onSpeakerClicked(id: String)
    fun onSignInClicked()

    sealed interface Message {
        val text: String

        data class User(override val text: String) : Message
        data class Agent(override val text: String) : Message
        data class System(override val text: String) : Message
        data class Error(override val text: String) : Message
        data class ToolCall(override val text: String) : Message

        /** What an answer is about, from the app's own data: drawn as the conference's cards. */
        data class Cards(
            val sessions: List<SessionDetails> = emptyList(),
            val speakers: List<SpeakerDetails> = emptyList(),
        ) : Message {
            override val text get() = (sessions.map { it.title } + speakers.map { it.name }).joinToString()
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
        /** The user's bookmarked sessions, by ID, for the answers' session cards. */
        val bookmarks: Set<String> = emptySet(),
    )
}

@OptIn(DelicateCoroutinesApi::class)
class DefaultConferenceAgentComponent(
    componentContext: ComponentContext,
    override val conference: String,
    private val user: User?,
    private val onSessionSelected: (id: String) -> Unit,
    private val onSpeakerSelected: (id: String) -> Unit,
    private val onSignIn: () -> Unit,
) : ConferenceAgentComponent, KoinComponent, ComponentContext by componentContext {

    private val assistant: ConferenceAssistant? = getKoin().getOrNull()
    private val repository: ConfettiRepository by inject()
    private val coroutineScope = coroutineScope()

    override val isLoggedIn: Boolean = user != null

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
        if (user != null) coroutineScope.launch { watchBookmarks(user) }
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
        if (input.isEmpty() || state.value.isLoading || unavailableReason != null) return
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
            try {
                val results = mutableListOf<ConferenceAssistant.Event.ToolResult>()
                chat.ask(input).collect { event ->
                    if (event is ConferenceAssistant.Event.ToolResult) results += event
                    state.update { it.copy(messages = it.messages.withEvent(event)) }
                }
                val answer = state.value.messages.last { it is ConferenceAgentComponent.Message.User || it is ConferenceAgentComponent.Message.Agent }
                if (answer is ConferenceAgentComponent.Message.Agent) {
                    val cards = loadCards(chooseCards(results, answer.text))
                    if (cards != null) state.update { it.copy(messages = it.messages + cards) }
                }
                state.update {
                    val questions = it.messages.filterIsInstance<ConferenceAgentComponent.Message.User>()
                    it.copy(followUps = followUpPrompts(results, questions.map { question -> question.text }))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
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
        if (state.value.isLoading || unavailableReason != null) return
        val current = chat
        chat = null
        coroutineScope.launch { current?.close() }
        state.update { initialState().copy(bookmarks = it.bookmarks) }
    }

    override fun addBookmark(sessionId: String) {
        coroutineScope.launch { repository.addBookmark(conference, user?.uid, user, sessionId) }
    }

    override fun removeBookmark(sessionId: String) {
        coroutineScope.launch { repository.removeBookmark(conference, user?.uid, user, sessionId) }
    }

    override fun onSessionClicked(id: String) = onSessionSelected(id)

    override fun onSpeakerClicked(id: String) = onSpeakerSelected(id)

    override fun onSignInClicked() = onSignIn()

    private suspend fun watchBookmarks(user: User) {
        val current = repository.bookmarks(conference, user.uid, user, FetchPolicy.CacheFirst).first().data
        state.update { it.copy(bookmarks = current?.bookmarks?.sessionIds.orEmpty().toSet()) }
        repository.watchBookmarks(conference, user.uid, user, current).collect { response ->
            val ids = response.data?.bookmarks?.sessionIds ?: return@collect
            state.update { it.copy(bookmarks = ids.toSet()) }
        }
    }

    /**
     * [choice] in full, as the conference's cards draw it: the tools' own results leave out what the
     * model doesn't need. Read with the queries the tools search, so from the cache they filled; one
     * that can't be read is left out, since the answer already says it in words. Null when there is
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
}
