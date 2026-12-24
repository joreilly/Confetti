package dev.johnoreilly.confetti.decompose

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import dev.johnoreilly.confetti.auth.User
import kotlinx.serialization.Serializable
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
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

class HomeViewModel(
    override val conference: String,
    override val user: User?,
    private val onShowAgent: () -> Unit,
    private val onShowSearch: () -> Unit,
) : ViewModel(), HomeComponent, KoinComponent {

    private val dateService: DateService by inject()

    private val sessionsComponent =
        SessionsSimpleComponent(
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
        val appSettings: AppSettings by inject()
        val forceEnable = appSettings.settings.getBoolean(AppSettings.FORCE_ENABLE_ASSISTANT, false)
        if (forceEnable) return true
        val assistant = getKoin().getOrNull<ConferenceAssistant>() ?: return false
        return assistant.availability() !is ConferenceAssistant.Availability.Unavailable
    }

    override fun onSearchClicked() {
        onShowSearch()
    }

    override fun onAgentClicked() {
        onShowAgent()
    }
}
