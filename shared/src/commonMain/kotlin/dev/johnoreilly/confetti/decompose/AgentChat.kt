package dev.johnoreilly.confetti.decompose

import com.apollographql.cache.normalized.FetchPolicy
import com.arkivanov.essenty.instancekeeper.InstanceKeeper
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

/** The chat over the app's own data. A function of its own, so that it can't hold on to a component. */
internal fun agentChat(
    conference: String,
    user: User?,
    provider: ConferenceAssistant?,
    repository: ConfettiRepository,
    saved: SavedAgentChat?,
) = AgentChat(
    conference = conference,
    userPhotoUrl = user?.photoUrl,
    provider = provider,
    saved = saved,
    loadCards = { repository.loadCards(conference, user, it) },
)

/**
 * A conversation with the assistant. Kept while the activity is recreated, so an answer in progress
 * carries on; once the process is gone, a new one picks up from what [save] gave.
 */
internal class AgentChat(
    private val conference: String,
    private val userPhotoUrl: String?,
    private val provider: ConferenceAssistant?,
    saved: SavedAgentChat?,
    private val loadCards: suspend (CardChoice) -> ConferenceAgentComponent.Message.Cards?,
    context: CoroutineContext = Dispatchers.Main.immediate,
) : InstanceKeeper.Instance {

    private val scope = CoroutineScope(context + SupervisorJob())
    private var assistant: ConferenceAssistant? = provider?.current
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<ConferenceAgentComponent.UiState> = _state.asStateFlow()

    private var chat: ConferenceAssistant.Chat? = null
    private var unavailableReason: String? = null

    /** Whom the saved conversation was had with, until [started] settles whether it carries on. */
    private var savedAssistant: String? = saved?.assistant

    /** The saved messages at the start of the conversation, until their cards are loaded again. */
    private var restoring: List<SavedMessage>? = null
    private var restoreJob: Job? = null

    /** Settles which assistant answers. */
    private val started: Job

    init {
        if (saved != null) {
            restoring = saved.messages
            _state.update {
                it.copy(
                    messages = it.messages + saved.messages.mapNotNull { message -> message.withoutCards() },
                    inputText = saved.draft,
                    followUps = saved.followUps,
                )
            }
        }
        started = scope.launch {
            val chosen = provider?.chosen()
            if (chosen !== assistant) {
                assistant = chosen
                _state.update { it.copy(messages = initialState().messages + it.messages.drop(1)) }
            }
            // A conversation stays with the assistant it was had with: one on the device must not be
            // sent to the cloud because the engine was changed meanwhile.
            if (saved != null && saved.assistant != description()) {
                restoring = null
                _state.update { initialState().copy(inputText = it.inputText) }
            }
            savedAssistant = null
        }
        if (saved != null) restoreJob = scope.launch {
            started.join()
            restoreCards()
        }
        // The entry point is only shown where the assistant is available, but the developer
        // option to force it on lands here anyway: say why it can't answer rather than failing
        // on the first question.
        scope.launch {
            started.join()
            val reason = when (val availability = assistant?.availability()) {
                null -> "The conference assistant isn't available on this platform."
                is ConferenceAssistant.Availability.Unavailable -> availability.reason
                ConferenceAssistant.Availability.Available -> null
                ConferenceAssistant.Availability.NeedsDownload -> {
                    _state.update {
                        it.copy(isInputEnabled = false, modelDownload = ConferenceAgentComponent.ModelDownload())
                    }
                    null
                }
            }
            if (reason != null) {
                unavailableReason = reason
                _state.update {
                    it.copy(
                        messages = it.messages + ConferenceAgentComponent.Message.Error(reason),
                        isInputEnabled = false,
                    )
                }
            }
        }
    }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onDestroy() {
        scope.cancel()
        val current = chat
        chat = null
        // The scope is cancelled by now; closing the chat must still happen.
        if (current != null) GlobalScope.launch { current.close() }
    }

    fun updateInputText(text: String) {
        _state.update { it.copy(inputText = text) }
    }

    fun sendMessage() {
        val input = _state.value.inputText.trim()
        if (input.isEmpty() || _state.value.isLoading || unavailableReason != null || _state.value.modelDownload != null) return
        if (assistant == null) return

        _state.update {
            it.copy(
                messages = it.messages + ConferenceAgentComponent.Message.User(input),
                inputText = "",
                isInputEnabled = false,
                isLoading = true,
                followUps = emptyList(),
            )
        }

        scope.launch {
            // An answer that cards may replace, held back until it is known whether they do: shown as
            // it streams, it would vanish when they arrive.
            var heldBack: ConferenceAssistant.Event.Answer? = null
            fun showHeldBack() {
                heldBack?.let { answer -> _state.update { it.copy(messages = it.messages.withEvent(answer)) } }
                heldBack = null
            }
            try {
                val chat = chat()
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
                        _state.update { it.copy(messages = it.messages.withEvent(event)) }
                    }
                }
                val text = answer
                val written = ui
                if (written != null) {
                    // The model's own UI is the answer's: the app adds no cards to it.
                    showHeldBack()
                    _state.update { it.copy(messages = it.messages + ConferenceAgentComponent.Message.Ui(written)) }
                } else if (text != null) {
                    // Written by the assistant's model where it can, else by the app.
                    val laidOut = chat.layout(input, text, results)
                    val layout = laidOut ?: layoutFor(results, text)
                    val choice = layout.toChoice()
                    val cards = loadCards(choice)?.let { it.copy(layout = (layout ?: it.layout).showing(it.layout.cards)) }
                    // The app only picks what the answer names; a model could leave some of it out.
                    if (cards != null && laidOut == null && cards.showAll(choice) && isOnlyAList(results, text, choice)) {
                        _state.update { it.copy(messages = it.messages.withCardsAsAnswer(cards)) }
                    } else {
                        showHeldBack()
                        if (cards != null) _state.update { it.copy(messages = it.messages + cards) }
                    }
                }
                _state.update {
                    val questions = it.messages.filterIsInstance<ConferenceAgentComponent.Message.User>()
                    it.copy(followUps = followUpPrompts(results, questions.map { question -> question.text }))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showHeldBack()
                _state.update {
                    it.copy(
                        messages = it.messages +
                            ConferenceAgentComponent.Message.Error("Error: ${e.message ?: e::class.simpleName}"),
                    )
                }
            } finally {
                _state.update { it.copy(isInputEnabled = true, isLoading = false) }
            }
        }
    }

    /** The assistant's side of the conversation, told what was said before when that was restored. */
    private suspend fun chat(): ConferenceAssistant.Chat {
        started.join()
        return chat ?: checkNotNull(assistant).startChat(conference, state.value.messages.exchanges()).also { chat = it }
    }

    fun restart() {
        if (state.value.isLoading || unavailableReason != null || state.value.modelDownload != null) return
        val current = chat
        chat = null
        restoreJob?.cancel()
        restoring = null
        scope.launch { current?.close() }
        _state.value = initialState()
    }

    fun downloadModel() {
        val assistant = assistant ?: return
        val download = _state.value.modelDownload ?: return
        if (download.progress != null) return
        fun show(download: ConferenceAgentComponent.ModelDownload) = _state.update { it.copy(modelDownload = download) }
        show(ConferenceAgentComponent.ModelDownload(progress = 0f))
        scope.launch {
            try {
                assistant.download().collect { show(ConferenceAgentComponent.ModelDownload(progress = it)) }
                _state.update { it.copy(modelDownload = null, isInputEnabled = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(ConferenceAgentComponent.ModelDownload(failed = true))
            }
        }
    }

    /**
     * What a new process needs to carry on. A question still being answered goes back to being the
     * draft: nothing will finish its answer.
     */
    fun save(): SavedAgentChat {
        val current = state.value
        val all = current.messages.drop(1)
        val restored = restoring.orEmpty()
        val messages = (restored + all.drop(restored.count { it.withoutCards() != null }).mapNotNull { it.toSaved() })
            // Found out again each time.
            .filter { it != SavedMessage.Error(unavailableReason.orEmpty()) }
        val asked = if (current.isLoading) messages.indexOfLast { it is SavedMessage.User } else -1
        return SavedAgentChat(
            assistant = savedAssistant ?: description(),
            messages = (if (asked >= 0) messages.take(asked) else messages).withinSavedSize(),
            draft = current.inputText.ifBlank { (messages.getOrNull(asked) as? SavedMessage.User)?.text.orEmpty() },
            followUps = current.followUps,
        )
    }

    /** Puts the cards back into the restored messages, from the app's data. */
    private suspend fun restoreCards() {
        val saved = restoring ?: return
        val messages = saved.mapNotNull { message ->
            if (message !is SavedMessage.Cards) return@mapNotNull message.withoutCards()
            val choice = message.layout.toChoice()
            val cards = try {
                loadCards(choice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            // Cards that are the answer must all be there; the words stand in for them otherwise.
            if (cards == null || (message.areTheAnswer && !cards.showAll(choice))) {
                message.withoutCards()
            } else {
                cards.copy(areTheAnswer = message.areTheAnswer, layout = message.layout.showing(cards.layout.cards))
            }
        }
        val shown = saved.count { it.withoutCards() != null }
        restoring = null
        _state.update { it.copy(messages = it.messages.take(1) + messages + it.messages.drop(1 + shown)) }
    }

    private fun description() = assistant?.description ?: DESCRIPTION

    private fun initialState() = ConferenceAgentComponent.UiState(
        userPhotoUrl = userPhotoUrl,
        messages = listOf(ConferenceAgentComponent.Message.System(description())),
    )

    private companion object {
        const val DESCRIPTION =
            "Hi, I'm a conference assistant. Ask me about sessions, speakers and topics at this conference."
    }
}

/**
 * [choice] in full, as the conference's cards draw it: the tools' own results leave out what the
 * model doesn't need. Read with the queries the tools search, so from the cache they filled; one
 * that can't be read is left out, and the answer then says it in words. Null when there is
 * nothing to show.
 */
private suspend fun ConfettiRepository.loadCards(
    conference: String,
    user: User?,
    choice: CardChoice,
): ConferenceAgentComponent.Message.Cards? {
    val sessions = if (choice.sessionIds.isEmpty()) emptyList() else {
        val all = sessions(conference, user?.uid, user, FetchPolicy.CacheFirst)
            .data?.sessions?.nodes.orEmpty().map { it.sessionDetails }.associateBy { it.id }
        choice.sessionIds.mapNotNull(all::get)
    }
    val speakers = if (choice.speakerIds.isEmpty()) emptyList() else {
        val all = conferenceData(conference, FetchPolicy.CacheFirst)
            .data?.speakers?.nodes.orEmpty().map { it.speakerDetails }.associateBy { it.id }
        choice.speakerIds.mapNotNull(all::get)
    }
    if (sessions.isEmpty() && speakers.isEmpty()) return null
    return ConferenceAgentComponent.Message.Cards(sessions, speakers)
}

internal fun AnswerLayout?.toChoice() = CardChoice(
    sessionIds = this?.cards.orEmpty().filter { !it.isSpeaker }.map { it.id },
    speakerIds = this?.cards.orEmpty().filter { it.isSpeaker }.map { it.id },
)

internal fun ConferenceAgentComponent.Message.Cards.showAll(choice: CardChoice): Boolean =
    sessions.size == choice.sessionIds.size && speakers.size == choice.speakerIds.size
