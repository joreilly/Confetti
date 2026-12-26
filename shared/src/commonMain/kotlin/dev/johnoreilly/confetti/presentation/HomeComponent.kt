package dev.johnoreilly.confetti.presentation

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.serialization.Serializable
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.agent.ConferenceAssistant
import dev.johnoreilly.confetti.utils.DateService
import dev.johnoreilly.confetti.utils.createCurrentLocalDateTimeFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

@Serializable
enum class HomeTab {
    Sessions,
    Speakers,
    Bookmarks,
    Account,
}

interface HomeComponent {

    val conference: String
    val user: User?
    val upcomingBookmarksCount: Flow<Int>

    suspend fun isAgentEnabled(): Boolean
    fun onSearchClicked()
    fun onAgentClicked()
}

@AssistedInject
class HomeViewModel(
    @Assisted override val conference: String,
    @Assisted override val user: User?,
    @Assisted private val onShowAgent: () -> Unit,
    @Assisted private val onShowSearch: () -> Unit,
    private val dateService: DateService,
    private val appSettings: AppSettings,
    private val conferenceAssistant: ConferenceAssistant?,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ViewModel(), HomeComponent {

    private val sessionsComponent =
        sessionsFactory.create(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
        )

    private val loadedSessions = sessionsComponent
        .uiState
        .filterIsInstance<SessionsUiState.Success>()

    private val bookmarks = loadedSessions
        .map { state -> state.bookmarks }

    private val sessions = loadedSessions
        .map { state ->
            state
                .sessionsByStartTimeList
                .flatMap { sessions -> sessions.values }
                .flatten()
        }
        .combine(bookmarks) { sessions, bookmarks ->
            sessions.filter { session -> session.id in bookmarks }
        }

    private val currentDateTimeFlow = dateService
        .createCurrentLocalDateTimeFlow()

    override val upcomingBookmarksCount: Flow<Int> = sessions
        .combine(currentDateTimeFlow) { sessions, now ->
            sessions.count { session -> session.endsAt >= now }
        }
        .flowOn(Dispatchers.Default)

    override suspend fun isAgentEnabled(): Boolean {
        val forceEnable = appSettings.settings.getBoolean(AppSettings.FORCE_ENABLE_ASSISTANT, false)
        if (forceEnable) return true
        val assistant = conferenceAssistant ?: return false
        return assistant.availability() !is ConferenceAssistant.Availability.Unavailable
    }

    override fun onSearchClicked() {
        onShowSearch()
    }

    override fun onAgentClicked() {
        onShowAgent()
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            onShowAgent: () -> Unit,
            onShowSearch: () -> Unit,
        ): HomeViewModel
    }
}
