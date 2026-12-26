@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.johnoreilly.confetti.presentation

import dev.johnoreilly.confetti.di.AppUiScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.cache.normalized.FetchPolicy
import conferenceDateFormat
import dev.johnoreilly.confetti.AppSettings
import dev.johnoreilly.confetti.ConfettiRepository
import dev.johnoreilly.confetti.GetBookmarksQuery
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.auth.User
import dev.johnoreilly.confetti.fragment.RoomDetails
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.fragment.SpeakerDetails
import dev.johnoreilly.confetti.isBreak
import dev.johnoreilly.confetti.isService
import dev.johnoreilly.confetti.utils.DateService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import sessionTimeFormat

data class ResponseData(
    val bookmarksResponse: ApolloResponse<GetBookmarksQuery.Data>,
    val sessionsResponse: ApolloResponse<GetConferenceDataQuery.Data>,
)

interface SessionsComponent {

    val isLoggedIn: Boolean
    val addErrorChannel: Channel<Int>
    val removeErrorChannel: Channel<Int>
    val uiState: StateFlow<SessionsUiState>

    fun addBookmark(sessionId: String)
    fun removeBookmark(sessionId: String)

    fun refresh()
    fun onSearch(searchString: String)
    fun onTrackSelectionChanged(tracks: Set<String>)
    fun onSessionClicked(id: String)
    /** A speaker tapped in a session card; nothing where the screen can't open one. */
    fun onSpeakerClicked(id: String) {}
    fun onSessionSelectionChanged(id: String?)
    fun onSignInClicked()
}

@AssistedInject
class SessionsViewModel(
    @Assisted private val conference: String,
    @Assisted private val user: User?,
    @Assisted private val onSessionSelected: (id: String) -> Unit,
    @Assisted private val onSignIn: () -> Unit,
    @Assisted persistTrackSelection: Boolean,
    @Assisted private val onSpeakerSelected: (id: String) -> Unit,
    private val repository: ConfettiRepository,
    sessionsFactory: SessionsSimpleComponent.Factory,
) : ViewModel(), SessionsComponent {

    private val simpleComponent =
        sessionsFactory.create(
            coroutineScope = viewModelScope,
            conference = conference,
            user = user,
            persistTrackSelection = persistTrackSelection,
        )

    private var addErrorCount = 1
    private var removeErrorCount = 1

    override val isLoggedIn: Boolean = user != null
    override val addErrorChannel: Channel<Int> = Channel<Int>()
    override val removeErrorChannel: Channel<Int> = Channel<Int>()
    override val uiState: StateFlow<SessionsUiState> = simpleComponent.uiState

    override fun addBookmark(sessionId: String) {
        viewModelScope.launch {
            val success = repository.addBookmark(conference, user?.uid, user, sessionId)
            if (!success) {
                addErrorChannel.send(addErrorCount++)
            }
        }
    }

    override fun removeBookmark(sessionId: String) {
        viewModelScope.launch {
            val success = repository.removeBookmark(conference, user?.uid, user, sessionId)
            if (!success) {
                removeErrorChannel.send(removeErrorCount++)
            }
        }
    }

    override fun refresh() {
        simpleComponent.refresh(forceRefresh = true)
    }

    override fun onSearch(searchString: String) {
        simpleComponent.onSearch(searchString = searchString)
    }

    override fun onTrackSelectionChanged(tracks: Set<String>) {
        simpleComponent.onTrackSelectionChanged(tracks)
    }

    override fun onSessionClicked(id: String) {
        onSessionSelected(id)
    }

    override fun onSpeakerClicked(id: String) {
        onSpeakerSelected(id)
    }

    override fun onSessionSelectionChanged(id: String?) {
        simpleComponent.onSessionSelectionChanged(id)
    }

    override fun onSignInClicked() {
        onSignIn()
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppUiScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(
            conference: String,
            user: User?,
            onSessionSelected: (id: String) -> Unit,
            onSignIn: () -> Unit,
            persistTrackSelection: Boolean = false,
            onSpeakerSelected: (id: String) -> Unit = {},
        ): SessionsViewModel
    }
}

@AssistedInject
class SessionsSimpleComponent(
    @Assisted private val coroutineScope: CoroutineScope,
    @Assisted private val conference: String,
    @Assisted private val user: User?,
    @Assisted private val date: LocalDate?,
    // Only screens that show the track filter row should persist (and so apply) the saved
    // selection - Home/Bookmarks/Search reuse this component and must stay unfiltered.
    @Assisted private val persistTrackSelection: Boolean,
    private val repository: ConfettiRepository,
    private val dateService: DateService,
    private val appSettings: AppSettings,
) {

    private val responseDatas = MutableStateFlow<ResponseData?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val selectedSessionId = MutableStateFlow<String?>(null)
    private val localSelectedTracks = MutableStateFlow(emptySet<String>())
    private val selectedTracks: Flow<Set<String>> =
        if (persistTrackSelection) appSettings.selectedTracksFlow(conference) else localSelectedTracks

    private var lastSessionsData: GetConferenceDataQuery.Data? = null
    private var cachedParsedData: ParsedConferenceData? = null

    val uiState: StateFlow<SessionsUiState> =
        combine(combineUiState(), searchQuery) { uiState, search ->
            filterSessions(uiState, search)
        }
            // Run heavy mapping and filtering operations on Default dispatcher to avoid blocking UI.
            // Default dispatcher is preferred over IO dispatcher because these are CPU-bound memory tasks.
            .flowOn(Dispatchers.Default)
            // When a screen first shows it, and when one comes back after the state was let go.
            .onStart { refresh(showLoading = responseDatas.value == null) }
            .stateIn(coroutineScope, SharingStarted.WhileSubscribed(5000), SessionsUiState.Loading)

    private var job: Job? = null

    fun refresh(showLoading: Boolean = false, forceRefresh: Boolean = false) {
        job?.cancel()
        job = coroutineScope.launch {
            isRefreshing.value = showLoading
            responseData(showLoading, forceRefresh).collect {
                isRefreshing.value = false
                responseDatas.value = it
            }
        }
    }

    fun onSearch(searchString: String) {
        searchQuery.value = searchString
    }

    fun onTrackSelectionChanged(tracks: Set<String>) {
        if (persistTrackSelection) {
            coroutineScope.launch { appSettings.setSelectedTracks(conference, tracks) }
        } else {
            localSelectedTracks.value = tracks
        }
    }

    fun onSessionSelectionChanged(id: String?) {
        selectedSessionId.value = id
    }

    private fun filterSessions(uiState: SessionsUiState, filter: String): SessionsUiState {
        return if (uiState is SessionsUiState.Success) {
            val dateSessions = if (date != null) {
                uiState.sessionsByStartTimeList.filter {
                    it.values.first().first().startsAt.date == date
                }
            } else {
                uiState.sessionsByStartTimeList
            }

            val textFilteredSessions = if (filter.isNotBlank()) {
                dateSessions.map { outerMap ->
                    outerMap.mapValues { (_, value) ->
                        value.filter { session ->
                            filterSessionDetails(session, filter)
                        }
                    }.filterValues { it.isNotEmpty() }
                }
            } else {
                dateSessions
            }

            val selectedTracks = uiState.selectedTracks
            val filteredSessions = if (selectedTracks.isNotEmpty()) {
                textFilteredSessions.map { outerMap ->
                    outerMap.mapValues { (_, value) ->
                        // Breaks/registration/etc. aren't tagged with any track - they're
                        // schedule-wide, not track-specific - so a track filter shouldn't hide
                        // them (matches nextappcon.com's own agenda filter behavior).
                        value.filter { session ->
                            session.isBreak() || session.isService() ||
                                session.tags.any { it in selectedTracks }
                        }
                    }.filterValues { it.isNotEmpty() }
                }
            } else {
                textFilteredSessions
            }

            uiState.copy(sessionsByStartTimeList = filteredSessions)
        } else {
            uiState
        }
    }

    private fun filterSessionDetails(details: SessionDetails, filter: String): Boolean {
        val ignoreCase = true
        return details.title.contains(filter, ignoreCase) ||
            details.sessionDescription.orEmpty().contains(filter, ignoreCase) ||
            details.room?.name?.contains(filter, ignoreCase) == true ||
            details.speakers.any { speaker ->
                speaker.sessionSpeakerDetails.name.contains(filter, ignoreCase)
            }
    }

    private fun responseData(showLoading: Boolean, forceRefresh: Boolean): Flow<ResponseData?> =
        flow {
            if (showLoading) {
                emit(null)
            }
            val fetchPolicy = if (forceRefresh) {
                FetchPolicy.NetworkOnly
            } else {
                FetchPolicy.CacheFirst
            }

            // get initial data
            coroutineScope {
                val bookmarksResponse = async {
                    repository.bookmarks(conference, user?.uid, user, fetchPolicy).first()
                }
                val sessionsResponse = async {
                    repository.conferenceData(conference, fetchPolicy)
                }

                ResponseData(bookmarksResponse.await(), sessionsResponse.await())
            }.also {
                emit(it)
            }
        }

    private fun combineUiState(): Flow<SessionsUiState> =
        responseDatas.flatMapLatest { responseData ->
            if (responseData == null) {
                flowOf(SessionsUiState.Loading)
            } else {
                val bookmarksData = responseData.bookmarksResponse.data
                combine(
                    repository.watchBookmarks(conference, user?.uid, user, bookmarksData)
                        .map { responseData.copy(bookmarksResponse = it) }
                        .onStart {
                            emit(responseData)
                        },
                    isRefreshing,
                    searchQuery,
                    combine(selectedSessionId, selectedTracks) { session, tracks -> session to tracks },
                    appSettings.notificationsEnabledFlow,
                    ::uiStates
                )
            }
        }

    private fun getSessionTime(session: SessionDetails): String {
        return session.startsAt.sessionTimeFormat()
    }

    private fun getOrParseConferenceData(sessionsData: GetConferenceDataQuery.Data): ParsedConferenceData {
        val lastData = lastSessionsData
        val cached = cachedParsedData
        if (lastData === sessionsData && cached != null) {
            return cached
        }

        val conferenceName = sessionsData.config.name
        val tracks = sessionsData.config.tracks
        val venueLat = sessionsData.venues.firstOrNull()?.latitude
        val venueLon = sessionsData.venues.firstOrNull()?.longitude
        val sessionsMap =
            sessionsData.sessions.nodes.map { it.sessionDetails }.groupBy { it.startsAt.date }
        val speakers = sessionsData.speakers.nodes.map { it.speakerDetails }
        val rooms = sessionsData.rooms.map { it.roomDetails }

        val confDates = sessionsMap.keys.toList().sorted()

        val sessionsByStartTimeList = mutableListOf<Map<String, List<SessionDetails>>>()
        confDates.forEach { confDate ->
            val sessions = sessionsMap[confDate] ?: emptyList()

            val sessionsByStartTime = sessions
                .groupBy { getSessionTime(it) }
                .mapValues { (_, sessionsList) ->
                    sessionsList.sortedBy { session -> rooms.indexOfFirst { it.name == session.room?.name } }
                }

            sessionsByStartTimeList.add(sessionsByStartTime)
        }

        val formattedConfDates = confDates.map { date ->
            date.atTime(0, 0).conferenceDateFormat()
        }

        val parsed = ParsedConferenceData(
            conferenceName = conferenceName,
            tracks = tracks,
            venueLat = venueLat,
            venueLon = venueLon,
            confDates = confDates,
            formattedConfDates = formattedConfDates,
            sessionsByStartTimeList = sessionsByStartTimeList,
            speakers = speakers,
            rooms = rooms
        )

        lastSessionsData = sessionsData
        cachedParsedData = parsed
        return parsed
    }

    private fun uiStates(
        refreshData: ResponseData,
        isRefreshing: Boolean,
        searchString: String,
        selectedSessionIdAndTracks: Pair<String?, Set<String>>,
        notificationsActive: Boolean,
    ): SessionsUiState {
        val (selectedSessionId, selectedTracks) = selectedSessionIdAndTracks
        val bookmarksResponse = refreshData.bookmarksResponse
        val sessionsResponse = refreshData.sessionsResponse
        val bookmarksData = bookmarksResponse.data
        val sessionsData = sessionsResponse.data

        if (sessionsData == null) {
            sessionsResponse.exception?.printStackTrace()
            sessionsResponse.errors?.let { println(it) }
            return SessionsUiState.Error
        }
        if (bookmarksData == null) {
            // The schedule is public; a failed bookmarks fetch (offline, or an expired or
            // rejected sign-in token) must not hide it behind "Couldn't load sessions".
            bookmarksResponse.exception?.printStackTrace()
            bookmarksResponse.errors?.let { println(it) }
        }

        val parsed = getOrParseConferenceData(sessionsData)

        return SessionsUiState.Success(
            now = dateService.now(),
            conference = conference,
            conferenceName = parsed.conferenceName,
            tracks = parsed.tracks,
            // Drop saved tracks the conference no longer has (renamed/removed), otherwise
            // they'd filter out every session with no chip left to deselect.
            selectedTracks = selectedTracks intersect parsed.tracks.map { it.name }.toSet(),
            venueLat = parsed.venueLat,
            venueLon = parsed.venueLon,
            confDates = parsed.confDates,
            formattedConfDates = parsed.formattedConfDates,
            sessionsByStartTimeList = parsed.sessionsByStartTimeList,
            speakers = parsed.speakers,
            rooms = parsed.rooms,
            bookmarks = bookmarksData?.bookmarks?.sessionIds.orEmpty().toSet(),
            isRefreshing = isRefreshing,
            searchString = searchString,
            selectedSessionId = selectedSessionId,
            notificationsActive = notificationsActive
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(
            coroutineScope: CoroutineScope,
            conference: String,
            user: User?,
            date: LocalDate? = null,
            persistTrackSelection: Boolean = false,
        ): SessionsSimpleComponent
    }
}

sealed interface SessionsUiState {
    object Loading : SessionsUiState
    object Error : SessionsUiState

    data class Success(
        val now: LocalDateTime,
        val conference: String,
        val conferenceName: String,
        val tracks: List<GetConferenceDataQuery.Track>,
        val selectedTracks: Set<String>,
        val venueLat: Double?,
        val venueLon: Double?,
        val confDates: List<LocalDate>,
        val formattedConfDates: List<String>,
        val sessionsByStartTimeList: List<Map<String, List<SessionDetails>>>,
        val speakers: List<SpeakerDetails>,
        val rooms: List<RoomDetails>,
        val bookmarks: Set<String>,
        val isRefreshing: Boolean,
        val searchString: String,
        val selectedSessionId: String?,
        val notificationsActive: Boolean
    ) : SessionsUiState
}

private data class ParsedConferenceData(
    val conferenceName: String,
    val tracks: List<GetConferenceDataQuery.Track>,
    val venueLat: Double?,
    val venueLon: Double?,
    val confDates: List<LocalDate>,
    val formattedConfDates: List<String>,
    val sessionsByStartTimeList: List<Map<String, List<SessionDetails>>>,
    val speakers: List<SpeakerDetails>,
    val rooms: List<RoomDetails>
)
