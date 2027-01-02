@file:OptIn(ExperimentalFoundationApi::class)

package dev.johnoreilly.confetti.ui.sessions

import dev.johnoreilly.confetti.decompose.ConferencePage
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.tooling.preview.Preview
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.preview.MobilePreviews
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.component.ErrorView
import dev.johnoreilly.confetti.ui.component.LoadingView
import dev.johnoreilly.confetti.ui.icons.MaterialSymbols
import dev.johnoreilly.confetti.ui.growsInto
import kotlin.math.abs

import androidx.compose.foundation.layout.PaddingValues
import dev.johnoreilly.confetti.isBreak
import dev.johnoreilly.confetti.isService
import dev.johnoreilly.confetti.listTags
import dev.johnoreilly.confetti.ui.LocalBottomNavigationPadding
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.SessionCardModel
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.ui.trackColor
import dev.johnoreilly.confetti.utils.thenNotNull
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding

/**
 * The agenda. The conference header, its promotion and the session cards are drawn by [components], the
 * context the screen's entry point supplies: Confetti's own composables, or a conference's designs.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SessionListView(

    uiState: SessionsUiState,
    sessionSelected: (sessionId: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onRefresh: () -> Unit,
    onNavigateToSignIn: () -> Unit,
    onTrackSelectionChanged: (Set<String>) -> Unit,
    isLoggedIn: Boolean,
    speakerSelected: ((speakerId: String) -> Unit)? = null,
    pagerState: PagerState = rememberSchedulePagerState(uiState),
    /** Whether the days scroll away with the schedule, for a window too short to keep them. */
    daysScrollAway: Boolean = false,
) {
    when (uiState) {
        SessionsUiState.Error -> ErrorView(onRefresh = onRefresh)
        SessionsUiState.Loading -> LoadingView()
        is SessionsUiState.Success -> {
            val scrollBehavior = if (daysScrollAway) TopAppBarDefaults.enterAlwaysScrollBehavior() else null
            Column(Modifier.thenNotNull(scrollBehavior) { nestedScroll(it.nestedScrollConnection) }) {
                val initialPageIndex by remember {
                    derivedStateOf { uiState.confDates.indexOf(uiState.now.date) }
                }

                val trackNames = remember(uiState.tracks) { uiState.tracks.map { it.name }.toSet() }
                // Items above the first sticky header: the conference's header and its home-feed
                // promotion, each when it has one.
                val hasHeader = components.hasConferenceHeader(uiState.conference)
                val promo = components.rememberPromo(HOME_FEED, uiState.conference, emptyMap())
                val hasPromo = !promo.isEmpty
                val headerItems = (if (hasHeader) 1 else 0) + (if (hasPromo) 1 else 0)

                ScheduleHeader(pagerState, uiState, onTrackSelectionChanged, scrollBehavior)

                HorizontalPager(
                    state = pagerState,
                    // workaround for collapsing toolbar glicthing during the nested pager's lazy list scroll.
                    pageNestedScrollConnection = remember { object : NestedScrollConnection {} },
                ) { page ->
                    val sessions = uiState.sessionsByStartTimeList[page]

                    val initialItemIndex by remember {
                        derivedStateOf {
                            // If initial page is null, we are in the wrong date and should not
                            // consider the current hour.
                            if (initialPageIndex != page) return@derivedStateOf 0

                            // Retrieves the initial item matching an hour block, including the
                            // aggregated index (ignores time grouping).
                            val initialItem = sessions
                                .values
                                .flatten()
                                .withIndex()
                                .minByOrNull { (_, session) ->
                                    val timeOfNowInMillis = uiState
                                        .now
                                        .time
                                        .toMillisecondOfDay()
                                    val timeOfSessionStartInMillis = session
                                        .startsAt
                                        .time
                                        .toMillisecondOfDay()
                                    abs(timeOfNowInMillis - timeOfSessionStartInMillis)
                                }

                            // Count the number of sticky headers until the initial item.
                            val stickyHeader = sessions
                                .entries
                                .withIndex()
                                .firstOrNull {
                                    it.value.value.contains(initialItem?.value)
                                }

                            val stickyHeaderIndex = stickyHeader?.index ?: 0
                            val initialItemIndex = initialItem?.index ?: 0

                            // Sum the index of the initial item and the sticky headers, after
                            // any conference header at the top.
                            headerItems + stickyHeaderIndex + initialItemIndex
                        }
                    }

                    val listState = rememberLazyListState(initialItemIndex)

                    // The items above the talks can come and go while the agenda is open. The talks
                    // have keys, so what the reader is looking at stays where it is; at the very top
                    // that would hide a new item above the screen, so the top stays the top.
                    val atTop = Snapshot.withoutReadObservation {
                        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                    }
                    val shownHeaderItems = remember { intArrayOf(headerItems) }
                    SideEffect {
                        if (shownHeaderItems[0] != headerItems) {
                            shownHeaderItems[0] = headerItems
                            if (atTop) listState.requestScrollToItem(0)
                        }
                    }

                    Box(
                        Modifier
                            .clipToBounds()
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = LocalBottomNavigationPadding.current)
                        ) {
                            // The conference's header, scrolling with the agenda: no item when
                            // it has none.
                            if (hasHeader) {
                                item(key = "conference-header") {
                                    // Never empty: while its design loads it draws nothing, and a
                                    // lazy list skips a first item with no height, so the agenda
                                    // would keep the next one at the top and open scrolled past
                                    // the header once it draws.
                                    Box(modifier = Modifier.heightIn(min = 1.dp).padding(horizontal = 16.dp, vertical = 8.dp)) {
                                        components.ConferenceHeader(uiState)
                                    }
                                }
                            }
                            // A promotion on the home feed, likewise its own item.
                            if (hasPromo) {
                                item(key = "promo-$HOME_FEED") {
                                    promo.Content(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
                                }
                            }

                            sessions.forEach { (startTime, sessions) ->

                                stickyHeader(key = startTime) {
                                    components.SectionHeader(uiState.conference, startTime, MaterialSymbols.Schedule)
                                }

                                itemsIndexed(sessions, key = { index, _ -> "$startTime#$index" }) { _, session ->
                                    val card = SessionCardModel(
                                        conference = uiState.conference,
                                        session = session,
                                        now = uiState.now,
                                        isBookmarked = uiState.bookmarks.contains(session.id),
                                        isLoggedIn = isLoggedIn,
                                        trackColor = session.trackColor(uiState.tracks),
                                        tags = session.listTags(trackNames, uiState.selectedTracks),
                                        sessionSelected = sessionSelected,
                                        addBookmark = addBookmark,
                                        removeBookmark = removeBookmark,
                                        onNavigateToSignIn = onNavigateToSignIn,
                                        speakerSelected = speakerSelected,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 16.dp, vertical = 6.dp)
                                            .growsInto(ConferencePage.Session(session.id))
                                    ) {
                                        components.SessionCard(card)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@MobilePreviews
@Composable
internal fun SessionListViewLoadedPreview() {
    ComponentsPreview {
        SessionListView(
            uiState = sessionsSuccessState,
            sessionSelected = {},
            addBookmark = {},
            removeBookmark = {},
            onRefresh = {},
            onNavigateToSignIn = {},
            onTrackSelectionChanged = {},
            isLoggedIn = false,
        )
    }
}

@Preview(name = "Loading", widthDp = 411, heightDp = 914, showBackground = true)
@Composable
internal fun SessionListViewLoadingPreview() {
    ComponentsPreview {
        SessionListView(
            uiState = SessionsUiState.Loading,
            sessionSelected = {},
            addBookmark = {},
            removeBookmark = {},
            onRefresh = {},
            onNavigateToSignIn = {},
            onTrackSelectionChanged = {},
            isLoggedIn = false,
        )
    }
}

@Preview(name = "Error", widthDp = 411, heightDp = 914, showBackground = true)
@Composable
internal fun SessionListViewErrorPreview() {
    ComponentsPreview {
        SessionListView(
            uiState = SessionsUiState.Error,
            sessionSelected = {},
            addBookmark = {},
            removeBookmark = {},
            onRefresh = {},
            onNavigateToSignIn = {},
            onTrackSelectionChanged = {},
            isLoggedIn = false,
        )
    }
}

/** The agenda's promotion placement. */
private const val HOME_FEED = "home.feed"
