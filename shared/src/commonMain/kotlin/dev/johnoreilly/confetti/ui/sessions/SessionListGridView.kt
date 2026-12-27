package dev.johnoreilly.confetti.ui.sessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.johnoreilly.confetti.ui.LocalBottomNavigationPadding
import coil3.compose.AsyncImage
import dev.johnoreilly.confetti.GetConferenceDataQuery
import dev.johnoreilly.confetti.decompose.SessionsUiState
import dev.johnoreilly.confetti.fragment.RoomDetails
import dev.johnoreilly.confetti.fragment.SessionDetails
import dev.johnoreilly.confetti.avatarUrl
import dev.johnoreilly.confetti.isLightning
import dev.johnoreilly.confetti.preview.ComponentsPreview
import dev.johnoreilly.confetti.preview.MobilePreviews
import dev.johnoreilly.confetti.preview.sessionsSuccessState
import dev.johnoreilly.confetti.ui.SignInDialog
import dev.johnoreilly.confetti.ui.trackColor
import dev.johnoreilly.confetti.ui.component.ErrorView
import dev.johnoreilly.confetti.ui.component.LoadingView
import dev.johnoreilly.confetti.ui.components.ConferenceComponents
import dev.johnoreilly.confetti.ui.components.ScheduleCardModel
import dev.johnoreilly.confetti.ui.icons.Bolt
import dev.johnoreilly.confetti.ui.icons.Bookmark
import dev.johnoreilly.confetti.ui.icons.ConfettiIcons
import dev.johnoreilly.confetti.utils.thenNotNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

// Width of the leading time-axis column, and each room column
private val TimeAxisWidth = 64.dp
private val RoomColumnWidth = 280.dp

// Height of the room-name header row, shared by the pinned time axis (as a matching spacer)
// and the scrollable room columns, so the two stay aligned.
private val RoomHeaderHeight = 56.dp
private val ShortRoomHeaderHeight = 40.dp

// Vertical scale of the grid: how tall one minute of conference time renders as.
private val MinuteHeight = 4.dp

// Interval, in minutes, between horizontal gridlines/time labels.
private const val GridSlotMinutes = 30

// Below this rendered height, a session card switches to a compact, title-only layout.
// Kept proportional to MinuteHeight so the same ~20-minute duration triggers compact mode.
private val CompactCardThreshold = 80.dp

private val SpeakersSpacerHeight = 4.dp
private val CardHorizontalPadding = 8.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
context(components: ConferenceComponents)
fun SessionListGridView(
    uiState: SessionsUiState,
    sessionSelected: (id: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit,
    isLoggedIn: Boolean,
    onRefresh: () -> Unit,
    onTrackSelectionChanged: (Set<String>) -> Unit,
    speakerSelected: (id: String) -> Unit,
    pagerState: PagerState = rememberSchedulePagerState(uiState),
    /** Whether the days scroll away with the schedule, for a window too short to keep them. */
    daysScrollAway: Boolean = false,
) {
    when (uiState) {
        SessionsUiState.Error -> ErrorView(onRefresh = onRefresh)
        SessionsUiState.Loading -> LoadingView()

        is SessionsUiState.Success -> {
            // Every day's grid at the same zoom.
            val zoom = rememberScheduleZoom()
            val scrollBehavior = if (daysScrollAway) TopAppBarDefaults.enterAlwaysScrollBehavior() else null
            Column(Modifier.thenNotNull(scrollBehavior) { nestedScroll(it.nestedScrollConnection) }) {
                ScheduleHeader(pagerState, uiState, onTrackSelectionChanged, scrollBehavior)

                HorizontalPager(
                    state = pagerState,
                    // workaround for collapsing toolbar glitching during the nested pager's grid scroll.
                    pageNestedScrollConnection = remember { object : NestedScrollConnection {} },
                ) { page ->
                    SessionScheduleGrid(
                        conference = uiState.conference,
                        confDate = uiState.confDates[page],
                        sessionsByStartTime = uiState.sessionsByStartTimeList[page],
                        allRooms = uiState.rooms,
                        tracks = uiState.tracks,
                        bookmarks = uiState.bookmarks,
                        sessionSelected = sessionSelected,
                        addBookmark = addBookmark,
                        removeBookmark = removeBookmark,
                        onNavigateToSignIn = onNavigateToSignIn,
                        isLoggedIn = isLoggedIn,
                        speakerSelected = speakerSelected,
                        roomHeaderHeight = if (daysScrollAway) ShortRoomHeaderHeight else RoomHeaderHeight,
                        zoom = zoom,
                    )
                }
            }
        }
    }
}

/**
 * Renders one conference day as a time-proportional grid: rooms as columns, a shared time axis
 * down the left, and sessions positioned/sized by their actual start/end time (like a calendar
 * day view) rather than bucketed into fixed-height rows. Sessions that genuinely overlap within
 * the same room are placed side-by-side as sub-columns instead of one silently hiding the other.
 */
@Composable
context(components: ConferenceComponents)
private fun SessionScheduleGrid(
    conference: String,
    confDate: LocalDate,
    sessionsByStartTime: Map<String, List<SessionDetails>>,
    allRooms: List<RoomDetails>,
    tracks: List<GetConferenceDataQuery.Track>,
    bookmarks: Set<String>,
    sessionSelected: (id: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit,
    isLoggedIn: Boolean,
    speakerSelected: (id: String) -> Unit,
    roomHeaderHeight: Dp,
    zoom: ScheduleZoom,
) {
    val daySessions = remember(sessionsByStartTime) {
        sessionsByStartTime.values.flatten().filter { it.room != null }
    }
    val rooms = remember(daySessions, allRooms) {
        allRooms.filter { room -> daySessions.any { it.room?.name == room.name } }
    }

    if (rooms.isEmpty() || daySessions.isEmpty()) {
        return
    }

    val gridStart = remember(daySessions) {
        floorToSlot(daySessions.minOf { it.startsAt.offsetMinutes(confDate) }, GridSlotMinutes)
    }
    val gridEnd = remember(daySessions) {
        ceilToSlot(daySessions.maxOf { it.endsAt.offsetMinutes(confDate) }, GridSlotMinutes)
    }

    val placedSessionsByRoom = remember(daySessions, rooms) {
        rooms.associateWith { room ->
            assignOverlapColumns(daySessions.filter { it.room?.name == room.name }, confDate)
        }
    }

    // The time intervals each room actually has a session running, so gridlines aren't drawn
    // across dead time in that room's column - whether that's before its first session, after
    // its last one, or a gap between two sessions (e.g. a room packed with short lightning talks
    // that don't quite line up with the other rooms' longer sessions).
    val roomSessionIntervals = remember(daySessions, rooms, confDate) {
        rooms.associateWith { room ->
            daySessions
                .filter { it.room?.name == room.name }
                .map { it.startsAt.offsetMinutes(confDate)..it.endsAt.offsetMinutes(confDate) }
        }
    }

    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val minuteHeight = MinuteHeight * zoom.rows
    val roomColumnWidth = RoomColumnWidth * zoom.columns
    val totalHeight = minuteHeight * (gridEnd - gridStart)

    val window by rememberScheduleWindow(
        zoom, horizontalScrollState, verticalScrollState,
        content = DpSize(RoomColumnWidth * rooms.size, MinuteHeight * (gridEnd - gridStart)),
    )

    Row(
        // The whole page, so a pinch may start beside the last room too.
        Modifier.fillMaxSize().scheduleZoom(
            zoom, horizontalScrollState, verticalScrollState,
            left = TimeAxisWidth + 1.dp, top = roomHeaderHeight,
        )
    ) {
        // Pinned time axis: scrolls vertically in lockstep with the room columns (shared scroll
        // state) but stays put when the room columns scroll horizontally, so you don't lose track
        // of what time you're looking at once you've scrolled past the first couple of rooms.
        Column {
            Spacer(Modifier.height(roomHeaderHeight))
            Box(Modifier.followZoom(zoom, verticalScrollState) { it.y }.verticalScroll(verticalScrollState)) {
                Box(
                    Modifier
                        .width(TimeAxisWidth)
                        .height(totalHeight)
                        .padding(bottom = 16.dp + LocalBottomNavigationPadding.current)
                ) {
                    var slotStart = gridStart
                    while (slotStart <= gridEnd) {
                        val y = minuteHeight * (slotStart - gridStart)
                        Text(
                            text = formatMinuteOfDay(slotStart),
                            modifier = Modifier
                                .offset(x = 0.dp, y = y - 8.dp)
                                .width(TimeAxisWidth - 8.dp),
                            textAlign = TextAlign.End,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        slotStart += GridSlotMinutes
                    }
                }
            }
        }

        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant)
        )

        Row(Modifier.followZoom(zoom, horizontalScrollState) { it.x }.horizontalScroll(horizontalScrollState)) {
            Column {
                Row(
                    modifier = Modifier.height(roomHeaderHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    rooms.forEach { room ->
                        Text(
                            modifier = Modifier.width(roomColumnWidth),
                            textAlign = TextAlign.Center,
                            // The conference's own typeface, where it has one.
                            style = MaterialTheme.typography.headlineSmall,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            text = room.name
                        )
                    }
                }

                Box(Modifier.followZoom(zoom, verticalScrollState) { it.y }.verticalScroll(verticalScrollState)) {
                    Box(
                        Modifier
                            .width(roomColumnWidth * rooms.size)
                            .height(totalHeight)
                            .padding(bottom = 16.dp + LocalBottomNavigationPadding.current)
                    ) {
                        var slotStart = gridStart
                        while (slotStart <= gridEnd) {
                            val y = minuteHeight * (slotStart - gridStart)
                            rooms.forEachIndexed { roomIndex, room ->
                                if (window.shows(roomColumnWidth * roomIndex, y, roomColumnWidth, 1.dp) &&
                                    roomSessionIntervals.getValue(room).any { slotStart in it }
                                ) {
                                    Box(
                                        Modifier
                                            .offset(x = roomColumnWidth * roomIndex, y = y)
                                            .width(roomColumnWidth)
                                            .height(1.dp)
                                            .background(MaterialTheme.colorScheme.outlineVariant)
                                    )
                                }
                            }
                            slotStart += GridSlotMinutes
                        }

                        rooms.forEachIndexed { roomIndex, _ ->
                            Box(
                                Modifier
                                    .offset(x = roomColumnWidth * roomIndex)
                                    .width(1.dp)
                                    .height(totalHeight)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                        }

                        rooms.forEachIndexed { roomIndex, room ->
                            placedSessionsByRoom.getValue(room).forEach { placed ->
                                val columnWidth = roomColumnWidth / placed.columnCount
                                val x = roomColumnWidth * roomIndex +
                                    columnWidth * placed.columnIndex
                                val y = minuteHeight * (placed.startOffset - gridStart)
                                val height = minuteHeight * (placed.endOffset - placed.startOffset)

                                if (window.shows(x, y, columnWidth, height)) {
                                    key(placed.session.id) {
                                        PlacedCard(
                                            conference = conference,
                                            session = placed.session,
                                            isBookmarked = placed.session.id in bookmarks,
                                            isLoggedIn = isLoggedIn,
                                            trackColor = placed.session.trackColor(tracks),
                                            x = x,
                                            y = y,
                                            width = columnWidth,
                                            height = height,
                                            resizing = zoom.zooming,
                                            sessionSelected = sessionSelected,
                                            addBookmark = addBookmark,
                                            removeBookmark = removeBookmark,
                                            onNavigateToSignIn = onNavigateToSignIn,
                                            speakerSelected = speakerSelected,
                                        )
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

/** A session's card at its place in the grid; apart from it, so scrolling composes only the cards that come into view. */
@Composable
context(components: ConferenceComponents)
private fun PlacedCard(
    conference: String,
    session: SessionDetails,
    isBookmarked: Boolean,
    isLoggedIn: Boolean,
    trackColor: Color?,
    x: Dp,
    y: Dp,
    width: Dp,
    height: Dp,
    resizing: Boolean,
    sessionSelected: (id: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit,
    speakerSelected: (id: String) -> Unit,
) {
    components.ScheduleCard(
        ScheduleCardModel(
            conference = conference,
            session = session,
            isBookmarked = isBookmarked,
            isLoggedIn = isLoggedIn,
            trackColor = trackColor,
            height = height,
            resizing = resizing,
            sessionSelected = sessionSelected,
            addBookmark = addBookmark,
            removeBookmark = removeBookmark,
            onNavigateToSignIn = onNavigateToSignIn,
            speakerSelected = speakerSelected,
        ),
        modifier = Modifier
            .offset(x = x, y = y)
            .width(width)
            .height(height)
            .padding(2.dp),
    )
}

/** A session as placed within a single room column: its time offsets and overlap sub-column. */
private data class PlacedSession(
    val session: SessionDetails,
    val startOffset: Int,
    val endOffset: Int,
    val columnIndex: Int,
    val columnCount: Int,
)

/**
 * Lays sessions for a single room out on a timeline, splitting genuinely overlapping sessions
 * into side-by-side sub-columns (the same greedy-interval-coloring approach a calendar day view
 * uses) instead of letting one silently hide the other.
 */
private fun assignOverlapColumns(
    sessions: List<SessionDetails>,
    confDate: LocalDate,
): List<PlacedSession> {
    data class Interval(val session: SessionDetails, val start: Int, val end: Int)

    val sorted = sessions
        .map { Interval(it, it.startsAt.offsetMinutes(confDate), it.endsAt.offsetMinutes(confDate)) }
        .sortedWith(compareBy({ it.start }, { it.end }))

    // Group into clusters of transitively-overlapping sessions.
    val clusters = mutableListOf<MutableList<Interval>>()
    var clusterEnd = Int.MIN_VALUE
    for (interval in sorted) {
        if (clusters.isEmpty() || interval.start >= clusterEnd) {
            clusters += mutableListOf(interval)
            clusterEnd = interval.end
        } else {
            clusters.last() += interval
            clusterEnd = maxOf(clusterEnd, interval.end)
        }
    }

    val result = mutableListOf<PlacedSession>()
    for (cluster in clusters) {
        val columnEnds = mutableListOf<Int>()
        val columnIndexOf = mutableMapOf<Interval, Int>()
        for (interval in cluster) {
            val freeColumn = columnEnds.indexOfFirst { it <= interval.start }
            if (freeColumn >= 0) {
                columnEnds[freeColumn] = interval.end
                columnIndexOf[interval] = freeColumn
            } else {
                columnEnds += interval.end
                columnIndexOf[interval] = columnEnds.size - 1
            }
        }
        val columnCount = columnEnds.size
        cluster.forEach { interval ->
            result += PlacedSession(
                session = interval.session,
                startOffset = interval.start,
                endOffset = interval.end,
                columnIndex = columnIndexOf.getValue(interval),
                columnCount = columnCount,
            )
        }
    }
    return result
}

private fun LocalDateTime.offsetMinutes(referenceDate: LocalDate): Int {
    val dayDiff = (date.toEpochDays() - referenceDate.toEpochDays()).toInt()
    return dayDiff * 24 * 60 + hour * 60 + minute
}

private fun floorToSlot(minutes: Int, slot: Int) = (minutes / slot) * slot
private fun ceilToSlot(minutes: Int, slot: Int) = ((minutes + slot - 1) / slot) * slot

private fun formatMinuteOfDay(minutes: Int): String {
    val normalized = ((minutes % (24 * 60)) + 24 * 60) % (24 * 60)
    val hour = normalized / 60
    val minute = normalized % 60
    return "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
}

/** Confetti's own card for a session in the grid ([ConferenceComponents.ScheduleCard]). */
@Composable
internal fun SessionGridCard(
    conference: String,
    session: SessionDetails,
    trackColor: Color?,
    isBookmarked: Boolean,
    height: Dp,
    sessionSelected: (id: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    removeBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit,
    isLoggedIn: Boolean,
    modifier: Modifier = Modifier,
) {
    val compact = height < CompactCardThreshold
    val isLightning = session.isLightning()
    val titleFontSize = if (compact) 12.sp else 16.sp
    val titleMaxLines = if (compact) 2 else 4
    val iconWidth = if (isLightning) (if (compact) 14.dp else 18.dp) else 0.dp

    Surface(
        modifier = modifier
            .clickable(onClick = { sessionSelected(session.id) })
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.primary)),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val textMeasurer = rememberTextMeasurer()
            // Single source of truth for the title's style, used for both the real Text below and
            // its measurement - merged onto the ambient style exactly like the Text composable
            // does internally, so a bare TextStyle(fontSize = ...) here can't silently disagree
            // with the ambient line-height and under-measure the title's real rendered height.
            val titleStyle = LocalTextStyle.current.merge(TextStyle(fontSize = titleFontSize))

            // How many speaker rows can physically fit below the title. Rather than guessing the
            // title's height from its line count, measure it for real (same style/maxLines/width
            // the Text below actually uses) - a static worst-case budget either overflows long
            // titles or, if conservative enough to never overflow, wastes room and hides speakers
            // that would have fit fine on a short title.
            val maxSpeakerRows = if (compact) {
                0
            } else {
                val titleWidthPx = with(density) {
                    (maxWidth - CardHorizontalPadding * 2 - iconWidth).roundToPx()
                }.coerceAtLeast(0)
                val titleLayout = remember(session.title, titleWidthPx, titleStyle) {
                    textMeasurer.measure(
                        text = session.title,
                        style = titleStyle,
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        constraints = Constraints(maxWidth = titleWidthPx),
                    )
                }
                val titleHeight = with(density) { titleLayout.size.height.toDp() }

                // Same reasoning for the speaker row: its avatar is a fixed 20dp, but the name
                // text's actual line height (which can run taller than the avatar depending on
                // font metrics) isn't - measure it with the exact style Speakers() renders with
                // rather than assuming it matches the avatar.
                val speakerTextStyle = MaterialTheme.typography.bodyMedium
                val speakerRowHeight = remember(speakerTextStyle, density) {
                    val nameLayout = textMeasurer.measure(
                        text = "Speaker Name",
                        style = speakerTextStyle,
                        maxLines = 1,
                    )
                    val nameHeight = with(density) { nameLayout.size.height.toDp() }
                    maxOf(20.dp, nameHeight) + 4.dp
                }

                val paddingV = 8.dp * 2
                val remainingAfterTitle = height - paddingV - titleHeight - SpeakersSpacerHeight
                (remainingAfterTitle / speakerRowHeight).toInt().coerceIn(0, MaxDisplayedSpeakers)
            }

            Column(
                modifier = Modifier.padding(
                    horizontal = CardHorizontalPadding,
                    vertical = if (compact) 4.dp else 8.dp
                ),
            ) {
                // The lightning marker always rides on the title line itself rather than in a
                // separate row/pill below it - a lightning talk is exactly the case where the
                // card is shortest on room, so any extra row is the first thing to get clipped.
                Row(verticalAlignment = Alignment.Top) {
                    if (isLightning) {
                        Icon(
                            imageVector = ConfettiIcons.Bolt,
                            contentDescription = "lightning",
                            modifier = Modifier
                                .size(if (compact) 12.dp else 16.dp)
                                .padding(top = 2.dp),
                        )
                        Spacer(Modifier.width(2.dp))
                    }
                    Text(
                        text = session.title,
                        style = titleStyle,
                        maxLines = titleMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                if (maxSpeakerRows > 0) {
                    Spacer(modifier = Modifier.height(SpeakersSpacerHeight))
                    Speakers(conference, session, maxVisible = maxSpeakerRows)
                }
            }
            // A left-edge accent in the session's track color, mirroring nextappcon.com's own
            // agenda - sessions with no matching track (or no track data at all) keep the plain
            // uniform border above instead of guessing at a fallback color.
            if (trackColor != null) {
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(trackColor)
                )
            }
            Bookmark(
                modifier = Modifier.align(Alignment.TopEnd),
                compact = compact,
                isBookmarked = isBookmarked,
                session = session,
                isLoggedIn = isLoggedIn,
                removeBookmark = removeBookmark,
                addBookmark = addBookmark,
                onNavigateToSignIn = onNavigateToSignIn
            )
        }
    }
}

// Cap how many speaker rows a card renders outright - a session with many co-speakers lists the
// rest as a "+N more" line instead of growing past the space the card's duration allows for.
private const val MaxDisplayedSpeakers = 2

@Composable
private fun Speakers(conference: String, session: SessionDetails, maxVisible: Int = MaxDisplayedSpeakers) {
    val speakers = session.speakers
    speakers.take(maxVisible).forEach { speaker ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val url = speaker.sessionSpeakerDetails.avatarUrl()
            if (url?.isNotEmpty() == true) {
                AsyncImage(
                    model = url,
                    contentDescription = speaker.sessionSpeakerDetails.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = speaker.sessionSpeakerDetails.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val hiddenCount = speakers.size - maxVisible
    if (hiddenCount > 0) {
        Text(
            text = "+$hiddenCount more",
            modifier = Modifier.padding(start = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Bookmark(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isBookmarked: Boolean,
    session: SessionDetails,
    isLoggedIn: Boolean,
    removeBookmark: (sessionId: String) -> Unit,
    addBookmark: (sessionId: String) -> Unit,
    onNavigateToSignIn: () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    if (isBookmarked) {
        val onClick = {
            if (isLoggedIn) {
                removeBookmark(session.id)
            } else {
                showDialog = true
            }
        }
        if (compact) {
            // A full IconButton enforces a 48dp minimum touch target, which doesn't fit a
            // lightning-talk-sized card - so trade that down for a small, directly-clickable icon.
            Icon(
                imageVector = ConfettiIcons.Bookmark,
                contentDescription = "remove bookmark",
                tint = MaterialTheme.colorScheme.primary,
                modifier = modifier
                    .padding(4.dp)
                    .size(14.dp)
                    .clickable(onClick = onClick)
            )
        } else {
            IconButton(
                modifier = modifier,
                onClick = onClick,
            ) {
                Icon(
                    imageVector = ConfettiIcons.Bookmark,
                    contentDescription = "remove bookmark",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    } else {
        // disable from this view for now
/*
        IconButton(
            modifier = modifier,
            onClick = {
                if (isLoggedIn) {
                    addBookmark(session.id)
                } else {
                    showDialog = true
                }
            }
        ) {
            Icon(
                imageVector = Icons.Outlined.BookmarkAdd,
                contentDescription = "add bookmark",
                modifier = Modifier.padding(8.dp)
            )
        }

 */
    }
    if (showDialog) {
        SignInDialog(
            onDismissRequest = { showDialog = false },
            onSignInClicked = onNavigateToSignIn
        )
    }
}

@MobilePreviews
@Composable
internal fun SessionListGridViewLoadedPreview() {
    ComponentsPreview {
        SessionListGridView(
            uiState = sessionsSuccessState,
            sessionSelected = {},
            addBookmark = {},
            removeBookmark = {},
            onNavigateToSignIn = {},
            isLoggedIn = false,
            onRefresh = {},
            onTrackSelectionChanged = {},
            speakerSelected = {},
        )
    }
}

@Preview(name = "Loading", widthDp = 960, heightDp = 600, showBackground = true)
@Composable
internal fun SessionListGridViewLoadingPreview() {
    ComponentsPreview {
        SessionListGridView(
            uiState = SessionsUiState.Loading,
            sessionSelected = {},
            addBookmark = {},
            removeBookmark = {},
            onNavigateToSignIn = {},
            isLoggedIn = false,
            onRefresh = {},
            onTrackSelectionChanged = {},
            speakerSelected = {},
        )
    }
}
